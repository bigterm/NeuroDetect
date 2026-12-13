from __future__ import annotations

import json
import subprocess
from pathlib import Path

from stt_service.errors import SttError


ALLOWED_MEDIA_TYPES = {
    "audio/webm",
    "audio/mp4",
    "audio/x-m4a",
    "audio/mpeg",
    "audio/ogg",
    "audio/wav",
    "audio/x-wav",
}

SUFFIXES = {
    "webm": ".webm",
    "mp4": ".mp4",
    "mpeg": ".mp3",
    "ogg": ".ogg",
    "wav": ".wav",
}


def normalize_media_type(value: str | None) -> str:
    return (value or "").split(";", 1)[0].strip().lower()


def detect_container(payload: bytes) -> str:
    if len(payload) >= 12 and payload[:4] == b"RIFF" and payload[8:12] == b"WAVE":
        return "wav"
    if payload.startswith(b"\x1a\x45\xdf\xa3"):
        return "webm"
    if len(payload) >= 12 and payload[4:8] == b"ftyp":
        return "mp4"
    if payload.startswith(b"OggS"):
        return "ogg"
    if payload.startswith(b"ID3") or (
        len(payload) >= 2 and payload[0] == 0xFF and payload[1] & 0xE0 == 0xE0
    ):
        return "mpeg"
    raise SttError(
        "INVALID_AUDIO_FORMAT",
        "The uploaded recording is not a supported audio container.",
        415,
    )


def validate_media_type(media_type: str | None) -> None:
    if normalize_media_type(media_type) not in ALLOWED_MEDIA_TYPES:
        raise SttError(
            "INVALID_AUDIO_FORMAT",
            "The browser supplied an unsupported audio media type.",
            415,
        )


def probe_duration(path: Path, timeout_seconds: float) -> float | None:
    try:
        completed = subprocess.run(
            [
                "ffprobe",
                "-v",
                "error",
                "-show_entries",
                "format=duration,format_name",
                "-of",
                "json",
                str(path),
            ],
            check=False,
            capture_output=True,
            text=True,
            timeout=timeout_seconds,
        )
    except FileNotFoundError as exception:
        raise SttError(
            "STT_MODEL_UNAVAILABLE",
            "The local audio decoder is not installed.",
            503,
        ) from exception
    except subprocess.TimeoutExpired as exception:
        raise SttError("AUDIO_DECODE_FAILED", "Audio inspection timed out.", 422) from exception

    if completed.returncode != 0:
        raise SttError(
            "AUDIO_DECODE_FAILED",
            "The recording could not be decoded as audio.",
            422,
        )
    try:
        metadata = json.loads(completed.stdout)
        raw_duration = metadata["format"].get("duration")
        if raw_duration in (None, "N/A"):
            return None
        duration = float(raw_duration)
    except (KeyError, TypeError, ValueError, json.JSONDecodeError) as exception:
        raise SttError(
            "AUDIO_DECODE_FAILED",
            "The recording duration could not be verified.",
            422,
        ) from exception
    if duration <= 0:
        raise SttError("NO_SPEECH_DETECTED", "The recording contains no usable audio.", 422)
    return duration


def decode_to_pcm(
    source: Path,
    destination: Path,
    timeout_seconds: float,
    max_output_seconds: float | None = None,
) -> None:
    duration_limit = ["-t", str(max_output_seconds)] if max_output_seconds is not None else []
    try:
        completed = subprocess.run(
            [
                "ffmpeg",
                "-nostdin",
                "-v",
                "error",
                "-y",
                "-i",
                str(source),
                "-vn",
                *duration_limit,
                "-ac",
                "1",
                "-ar",
                "16000",
                "-c:a",
                "pcm_s16le",
                str(destination),
            ],
            check=False,
            capture_output=True,
            timeout=timeout_seconds,
        )
    except FileNotFoundError as exception:
        raise SttError(
            "STT_MODEL_UNAVAILABLE",
            "The local audio decoder is not installed.",
            503,
        ) from exception
    except subprocess.TimeoutExpired as exception:
        raise SttError("AUDIO_DECODE_FAILED", "Audio decoding timed out.", 422) from exception

    if completed.returncode != 0 or not destination.exists() or destination.stat().st_size <= 44:
        raise SttError(
            "AUDIO_DECODE_FAILED",
            "The recording could not be converted into usable speech audio.",
            422,
        )

