from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path


@dataclass(frozen=True)
class Settings:
    host: str = "127.0.0.1"
    port: int = 8092
    model_cache: Path = Path.home() / ".cache" / "neurodetect" / "piper"
    english_voice: str = "en_US-kristin-medium"
    hindi_voice: str = "hi_IN-pratham-medium"
    max_text_characters: int = 1000
    inference_timeout_seconds: float = 30.0
    max_concurrency: int = 1

    @classmethod
    def from_environment(cls) -> "Settings":
        return cls(
            host=os.getenv("TTS_HOST", "127.0.0.1"),
            port=int(os.getenv("TTS_PORT", "8092")),
            model_cache=Path(
                os.getenv("TTS_MODEL_CACHE", str(Path.home() / ".cache" / "neurodetect" / "piper"))
            ).expanduser(),
            english_voice=os.getenv("TTS_ENGLISH_VOICE", "en_US-kristin-medium"),
            hindi_voice=os.getenv("TTS_HINDI_VOICE", "hi_IN-pratham-medium"),
            max_text_characters=int(os.getenv("TTS_MAX_TEXT_CHARACTERS", "1000")),
            inference_timeout_seconds=float(os.getenv("TTS_INFERENCE_TIMEOUT_SECONDS", "30")),
            max_concurrency=max(1, int(os.getenv("TTS_MAX_CONCURRENCY", "1"))),
        )

