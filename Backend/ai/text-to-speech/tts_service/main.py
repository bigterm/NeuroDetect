from __future__ import annotations

import asyncio
import logging
import re
from collections.abc import Callable
from contextlib import asynccontextmanager
from time import perf_counter

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, Response
from pydantic import BaseModel, Field

from tts_service.config import Settings
from tts_service.errors import TtsError
from tts_service.model import PiperSynthesizer, SpeechSynthesizer


LOGGER = logging.getLogger("neurodetect.tts")
REQUEST_ID = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._:-]{0,127}$")
LANGUAGES = {"en", "hi", "hi-Latn"}
CONTROL_CHARACTERS = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")


class SynthesisRequest(BaseModel):
    text: str = Field(min_length=1)
    language: str
    synthesisRequestId: str


def create_app(
    settings: Settings | None = None,
    model_factory: Callable[[Settings], SpeechSynthesizer] | None = None,
) -> FastAPI:
    selected = settings or Settings.from_environment()
    factory = model_factory or PiperSynthesizer

    @asynccontextmanager
    async def lifespan(application: FastAPI):
        application.state.model = None
        application.state.model_error = None
        application.state.inference_gate = asyncio.Semaphore(selected.max_concurrency)
        try:
            application.state.model = await asyncio.to_thread(factory, selected)
        except Exception as exception:
            LOGGER.exception("Local speech synthesis models failed to load")
            application.state.model_error = exception
        yield

    application = FastAPI(
        title="NeuroDetect Local Text-to-Speech",
        version="1.0.0",
        docs_url=None,
        redoc_url=None,
        openapi_url=None,
        lifespan=lifespan,
    )

    @application.exception_handler(TtsError)
    async def tts_error_handler(request: Request, exception: TtsError) -> JSONResponse:
        return JSONResponse(
            status_code=exception.status_code,
            content={
                "code": exception.code,
                "message": exception.message,
                "requestId": request.headers.get("X-Correlation-ID"),
            },
        )

    @application.exception_handler(RequestValidationError)
    async def validation_error_handler(request: Request, _: RequestValidationError) -> JSONResponse:
        return JSONResponse(
            status_code=400,
            content={
                "code": "INVALID_SYNTHESIS_REQUEST",
                "message": "The synthesis request is malformed.",
                "requestId": request.headers.get("X-Correlation-ID"),
            },
        )

    @application.exception_handler(Exception)
    async def unexpected_error_handler(request: Request, exception: Exception) -> JSONResponse:
        LOGGER.exception("Unexpected local speech synthesis failure", exc_info=exception)
        return JSONResponse(
            status_code=500,
            content={
                "code": "SYNTHESIS_FAILED",
                "message": "The local speech synthesis request could not be completed.",
                "requestId": request.headers.get("X-Correlation-ID"),
            },
        )

    @application.get("/health")
    async def health(request: Request) -> dict[str, object]:
        model: SpeechSynthesizer | None = request.app.state.model
        return {
            "status": "UP" if model is not None else "DEGRADED",
            "modelReady": model is not None,
            "runtime": "piper-tts",
            "models": model.models if model is not None else {},
            "languages": ["en", "hi", "hi-Latn"],
            "maxTextCharacters": selected.max_text_characters,
            "modelLoadSeconds": round(model.load_seconds, 3) if model is not None else None,
        }

    @application.post("/synthesize")
    async def synthesize(payload: SynthesisRequest, request: Request) -> Response:
        text = payload.text.strip()
        if not REQUEST_ID.fullmatch(payload.synthesisRequestId):
            raise TtsError("INVALID_SYNTHESIS_REQUEST", "The synthesis request reference is invalid.", 400)
        if payload.language not in LANGUAGES:
            raise TtsError("TTS_LANGUAGE_UNAVAILABLE", "The requested speech language is unavailable.", 422)
        if not text or len(text) > selected.max_text_characters or CONTROL_CHARACTERS.search(text):
            raise TtsError("INVALID_SYNTHESIS_REQUEST", "The question text is invalid or too long.", 400)
        model: SpeechSynthesizer | None = request.app.state.model
        if model is None:
            raise TtsError("TTS_MODEL_UNAVAILABLE", "The local speech synthesis model is not ready.", 503)
        try:
            await asyncio.wait_for(request.app.state.inference_gate.acquire(), timeout=0.05)
        except TimeoutError as exception:
            raise TtsError("TTS_BUSY", "The local speech model is already generating audio.", 429) from exception

        started = perf_counter()
        task = asyncio.create_task(asyncio.to_thread(model.synthesize, text, payload.language))
        release_immediately = True
        try:
            try:
                audio = await asyncio.wait_for(asyncio.shield(task), selected.inference_timeout_seconds)
            except TimeoutError as exception:
                release_immediately = False
                task.add_done_callback(lambda _: request.app.state.inference_gate.release())
                raise TtsError("TTS_TIMEOUT", "Local speech synthesis timed out.", 504) from exception
        finally:
            if release_immediately:
                request.app.state.inference_gate.release()

        if not audio.content.startswith(b"RIFF") or len(audio.content) <= 44:
            raise TtsError("INVALID_TTS_RESPONSE", "The speech model returned invalid audio.", 502)
        return Response(
            content=audio.content,
            media_type="audio/wav",
            headers={
                "Cache-Control": "private, max-age=3600",
                "X-TTS-Request-ID": payload.synthesisRequestId,
                "X-TTS-Language": payload.language,
                "X-TTS-Model": audio.model,
                "X-TTS-Duration-Seconds": f"{audio.duration_seconds:.3f}",
                "X-TTS-Inference-Seconds": f"{perf_counter() - started:.3f}",
                "X-TTS-Sample-Rate": str(audio.sample_rate),
            },
        )

    return application


app = create_app()

