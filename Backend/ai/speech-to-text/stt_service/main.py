from __future__ import annotations

import asyncio
import logging
import re
import tempfile
from collections.abc import Callable
from contextlib import asynccontextmanager
from pathlib import Path
from time import perf_counter
from typing import Annotated, Any

from fastapi import FastAPI, File, Form, Request, UploadFile
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel

from stt_service.audio import (
    SUFFIXES,
    decode_to_pcm,
    detect_container,
    probe_duration,
    validate_media_type,
)
from stt_service.config import Settings
from stt_service.errors import SttError
from stt_service.model import FasterWhisperModel, SpeechModel


LOGGER = logging.getLogger("neurodetect.stt")
REQUEST_ID_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._:-]{0,127}$")
LANGUAGE_HINTS = {"auto": None, "en": "en", "hi": "hi", "hi-Latn": "hi"}


class HealthResponse(BaseModel):
    status: str
    modelReady: bool
    model: str
    device: str
    computeType: str
    maxDurationSeconds: float
    maxUploadBytes: int
    modelLoadSeconds: float | None


class TranscriptionResponse(BaseModel):
    transcriptionRequestId: str
    status: str
    text: str
    detectedLanguage: str | None
    requestedLanguage: str
    model: str
    durationSeconds: float
    inferenceSeconds: float
    processingSeconds: float
    requiresUserConfirmation: bool
    warnings: list[str]


def create_app(
    settings: Settings | None = None,
    model_factory: Callable[[Settings], SpeechModel] | None = None,
) -> FastAPI:
    selected = settings or Settings.from_environment()
    factory = model_factory or FasterWhisperModel

    @asynccontextmanager
    async def lifespan(application: FastAPI):
        application.state.settings = selected
        application.state.inference_gate = asyncio.Semaphore(selected.max_concurrency)
        application.state.model = None
        application.state.model_error = None
        try:
            application.state.model = await asyncio.to_thread(factory, selected)
        except Exception as exception:  # model diagnostics remain server-side
            LOGGER.exception("Local speech model failed to load")
            application.state.model_error = exception
        yield

    application = FastAPI(
        title="NeuroDetect Local Speech-to-Text",
        version="1.0.0",
        docs_url=None,
        redoc_url=None,
        openapi_url=None,
        lifespan=lifespan,
    )

    @application.exception_handler(SttError)
    async def stt_error_handler(request: Request, exception: SttError) -> JSONResponse:
        request_id = request.headers.get("X-Correlation-ID")
        return JSONResponse(
            status_code=exception.status_code,
            content={"code": exception.code, "message": exception.message, "requestId": request_id},
        )

    @application.exception_handler(RequestValidationError)
    async def validation_error_handler(request: Request, _: RequestValidationError) -> JSONResponse:
        return JSONResponse(
            status_code=400,
            content={
                "code": "INVALID_TRANSCRIPTION_REQUEST",
                "message": "The transcription request is malformed.",
                "requestId": request.headers.get("X-Correlation-ID"),
            },
        )

    @application.exception_handler(Exception)
    async def unexpected_error_handler(request: Request, exception: Exception) -> JSONResponse:
        LOGGER.exception("Unexpected local transcription failure", exc_info=exception)
        return JSONResponse(
            status_code=500,
            content={
                "code": "TRANSCRIPTION_FAILED",
                "message": "The local transcription request could not be completed.",
                "requestId": request.headers.get("X-Correlation-ID"),
            },
        )

    @application.get("/health", response_model=HealthResponse)
    async def health(request: Request) -> HealthResponse:
        model: SpeechModel | None = request.app.state.model
        return HealthResponse(
            status="UP" if model is not None else "DEGRADED",
            modelReady=model is not None,
            model=model.model_identifier if model is not None else f"faster-whisper-{selected.model}",
            device=selected.device,
            computeType=selected.compute_type,
            maxDurationSeconds=selected.max_duration_seconds,
            maxUploadBytes=selected.max_upload_bytes,
            modelLoadSeconds=round(model.load_seconds, 3) if model is not None else None,
        )

    @application.post("/transcribe", response_model=TranscriptionResponse)
    async def transcribe(
        request: Request,
        audio: Annotated[UploadFile, File()],
        client_request_id: Annotated[str, Form(alias="clientRequestId")],
        language_hint: Annotated[str, Form(alias="languageHint")] = "auto",
        task: Annotated[str, Form()] = "transcribe",
    ) -> TranscriptionResponse:
        started = perf_counter()
        if not REQUEST_ID_PATTERN.fullmatch(client_request_id):
            raise SttError(
                "INVALID_TRANSCRIPTION_REQUEST",
                "The transcription request reference is invalid.",
                400,
            )
        if language_hint not in LANGUAGE_HINTS:
            raise SttError(
                "INVALID_TRANSCRIPTION_REQUEST",
                "The language hint must be auto, en, hi or hi-Latn.",
                400,
            )
        if task != "transcribe":
            raise SttError(
                "INVALID_TRANSCRIPTION_REQUEST",
                "Only transcription is supported.",
                400,
            )
        model: SpeechModel | None = request.app.state.model
        if model is None:
            raise SttError(
                "STT_MODEL_UNAVAILABLE",
                "The local speech model is not ready.",
                503,
            )

        validate_media_type(audio.content_type)
        try:
            payload = await audio.read(selected.max_upload_bytes + 1)
        finally:
            await audio.close()
        if not payload:
            raise SttError("EMPTY_AUDIO", "The recording is empty.", 400)
        if len(payload) > selected.max_upload_bytes:
            raise SttError(
                "AUDIO_TOO_LARGE",
                "The recording exceeds the configured upload limit.",
                413,
            )
        container = detect_container(payload)

        with tempfile.TemporaryDirectory(prefix="neurodetect-stt-") as directory:
            temporary = Path(directory)
            source = temporary / f"recording{SUFFIXES[container]}"
            decoded = temporary / "recording-pcm.wav"
            source.write_bytes(payload)
            duration = await asyncio.to_thread(
                probe_duration,
                source,
                selected.decode_timeout_seconds,
            )
            if duration is not None and duration > selected.max_duration_seconds:
                raise SttError(
                    "AUDIO_TOO_LONG",
                    "The recording exceeds the configured duration limit.",
                    413,
                )
            await asyncio.to_thread(
                decode_to_pcm,
                source,
                decoded,
                selected.decode_timeout_seconds,
                selected.max_duration_seconds + 1,
            )
            if duration is None:
                duration = await asyncio.to_thread(
                    probe_duration,
                    decoded,
                    selected.decode_timeout_seconds,
                )
                if duration is None:
                    raise SttError(
                        "AUDIO_DECODE_FAILED",
                        "The recording duration could not be verified.",
                        422,
                    )
                if duration > selected.max_duration_seconds:
                    raise SttError(
                        "AUDIO_TOO_LONG",
                        "The recording exceeds the configured duration limit.",
                        413,
                    )

            try:
                await asyncio.wait_for(request.app.state.inference_gate.acquire(), timeout=0.05)
            except TimeoutError as exception:
                raise SttError(
                    "STT_BUSY",
                    "The local speech model is already processing another recording.",
                    429,
                ) from exception

            inference_started = perf_counter()
            inference_task = asyncio.create_task(
                asyncio.to_thread(model.transcribe, decoded, LANGUAGE_HINTS[language_hint])
            )
            release_immediately = True
            try:
                try:
                    result = await asyncio.wait_for(
                        asyncio.shield(inference_task),
                        timeout=selected.inference_timeout_seconds,
                    )
                except TimeoutError as exception:
                    release_immediately = False
                    inference_task.add_done_callback(
                        lambda _: request.app.state.inference_gate.release()
                    )
                    raise SttError(
                        "STT_TIMEOUT",
                        "Local speech recognition timed out.",
                        504,
                    ) from exception
            finally:
                if release_immediately:
                    request.app.state.inference_gate.release()

            inference_seconds = perf_counter() - inference_started
            transcript = result.text.strip()
            if not transcript:
                raise SttError(
                    "NO_SPEECH_DETECTED",
                    "No reliable speech was detected. Try recording again or type your answer.",
                    422,
                )
            processing_seconds = perf_counter() - started
            return TranscriptionResponse(
                transcriptionRequestId=client_request_id,
                status="TRANSCRIBED",
                text=transcript,
                detectedLanguage=result.detected_language,
                requestedLanguage=language_hint,
                model=model.model_identifier,
                durationSeconds=round(duration, 3),
                inferenceSeconds=round(inference_seconds, 3),
                processingSeconds=round(processing_seconds, 3),
                requiresUserConfirmation=True,
                warnings=[],
            )

    return application


app = create_app()

