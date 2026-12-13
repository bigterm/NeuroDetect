from __future__ import annotations

import io
import wave
from dataclasses import dataclass
from pathlib import Path
from time import perf_counter
from typing import Protocol

from piper import PiperVoice

from tts_service.config import Settings


@dataclass(frozen=True)
class SynthesizedAudio:
    content: bytes
    sample_rate: int
    duration_seconds: float
    model: str


class SpeechSynthesizer(Protocol):
    load_seconds: float
    models: dict[str, str]

    def synthesize(self, text: str, language: str) -> SynthesizedAudio: ...


class PiperSynthesizer:
    def __init__(self, settings: Settings) -> None:
        started = perf_counter()
        self._voices: dict[str, tuple[str, PiperVoice]] = {}
        for language, model_name in {
            "en": settings.english_voice,
            "hi": settings.hindi_voice,
        }.items():
            model_path = settings.model_cache / f"{model_name}.onnx"
            config_path = settings.model_cache / f"{model_name}.onnx.json"
            if not model_path.is_file() or not config_path.is_file():
                raise FileNotFoundError(f"Required local voice is missing: {model_name}")
            self._voices[language] = (
                model_name,
                PiperVoice.load(str(model_path), config_path=str(config_path), use_cuda=False),
            )
        self.models = {language: model for language, (model, _) in self._voices.items()}
        self.load_seconds = perf_counter() - started

    def synthesize(self, text: str, language: str) -> SynthesizedAudio:
        voice_language = "hi" if language in {"hi", "hi-Latn"} else "en"
        model_name, voice = self._voices[voice_language]
        output = io.BytesIO()
        with wave.open(output, "wb") as wav_file:
            voice.synthesize_wav(text, wav_file)
        content = output.getvalue()
        with wave.open(io.BytesIO(content), "rb") as wav_file:
            sample_rate = wav_file.getframerate()
            duration = wav_file.getnframes() / sample_rate
        return SynthesizedAudio(content, sample_rate, duration, model_name)

