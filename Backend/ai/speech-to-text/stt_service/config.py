from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path


def _boolean(name: str, default: bool) -> bool:
    value = os.getenv(name)
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


@dataclass(frozen=True)
class Settings:
    host: str = "127.0.0.1"
    port: int = 8091
    model: str = "small"
    device: str = "cpu"
    compute_type: str = "int8"
    model_cache: Path = Path.home() / ".cache" / "neurodetect" / "whisper"
    local_files_only: bool = True
    max_upload_bytes: int = 10 * 1024 * 1024
    max_duration_seconds: float = 60.0
    decode_timeout_seconds: float = 20.0
    inference_timeout_seconds: float = 120.0
    max_concurrency: int = 1

    @classmethod
    def from_environment(cls) -> "Settings":
        return cls(
            host=os.getenv("STT_HOST", "127.0.0.1"),
            port=int(os.getenv("STT_PORT", "8091")),
            model=os.getenv("STT_MODEL", "small"),
            device=os.getenv("STT_DEVICE", "cpu"),
            compute_type=os.getenv("STT_COMPUTE_TYPE", "int8"),
            model_cache=Path(
                os.getenv(
                    "STT_MODEL_CACHE",
                    str(Path.home() / ".cache" / "neurodetect" / "whisper"),
                )
            ).expanduser(),
            local_files_only=_boolean("STT_LOCAL_FILES_ONLY", True),
            max_upload_bytes=int(os.getenv("STT_MAX_UPLOAD_BYTES", str(10 * 1024 * 1024))),
            max_duration_seconds=float(os.getenv("STT_MAX_DURATION_SECONDS", "60")),
            decode_timeout_seconds=float(os.getenv("STT_DECODE_TIMEOUT_SECONDS", "20")),
            inference_timeout_seconds=float(os.getenv("STT_INFERENCE_TIMEOUT_SECONDS", "120")),
            max_concurrency=max(1, int(os.getenv("STT_MAX_CONCURRENCY", "1"))),
        )

