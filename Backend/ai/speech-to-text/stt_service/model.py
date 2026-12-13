from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from time import perf_counter
from typing import Protocol

from stt_service.config import Settings


@dataclass(frozen=True)
class ModelTranscription:
    text: str
    detected_language: str | None


class SpeechModel(Protocol):
    model_identifier: str
    load_seconds: float

    def transcribe(self, audio_path: Path, language: str | None) -> ModelTranscription: ...


class FasterWhisperModel:
    def __init__(self, settings: Settings) -> None:
        from faster_whisper import WhisperModel

        settings.model_cache.mkdir(parents=True, exist_ok=True)
        started = perf_counter()
        self._model = WhisperModel(
            settings.model,
            device=settings.device,
            compute_type=settings.compute_type,
            download_root=str(settings.model_cache),
            local_files_only=settings.local_files_only,
        )
        self.load_seconds = perf_counter() - started
        self.model_identifier = f"faster-whisper-{settings.model}"

    def transcribe(self, audio_path: Path, language: str | None) -> ModelTranscription:
        segments, info = self._model.transcribe(
            str(audio_path),
            task="transcribe",
            language=language,
            beam_size=5,
            vad_filter=True,
            vad_parameters={"min_silence_duration_ms": 500},
            condition_on_previous_text=False,
        )
        text = " ".join(segment.text.strip() for segment in segments if segment.text.strip()).strip()
        detected = getattr(info, "language", None)
        return ModelTranscription(text=text, detected_language=detected)

