from __future__ import annotations

import subprocess
from pathlib import Path

import pytest

from stt_service.audio import decode_to_pcm, detect_container, normalize_media_type, probe_duration
from stt_service.errors import SttError


@pytest.mark.parametrize(
    ("payload", "container"),
    [
        (b"RIFF\x00\x00\x00\x00WAVE", "wav"),
        (b"\x1a\x45\xdf\xa3synthetic", "webm"),
        (b"\x00\x00\x00\x18ftypisom", "mp4"),
        (b"OggSsynthetic", "ogg"),
        (b"ID3synthetic", "mpeg"),
    ],
)
def test_detects_supported_container_magic(payload: bytes, container: str) -> None:
    assert detect_container(payload) == container


def test_rejects_non_audio_payload() -> None:
    with pytest.raises(SttError) as error:
        detect_container(b"not audio")
    assert error.value.code == "INVALID_AUDIO_FORMAT"


def test_normalizes_browser_codec_parameters() -> None:
    assert normalize_media_type("audio/webm;codecs=opus") == "audio/webm"


def test_browser_webm_without_container_duration_uses_decoded_audio_fallback(
    tmp_path: Path,
    monkeypatch,
) -> None:
    monkeypatch.setattr(
        subprocess,
        "run",
        lambda *_args, **_kwargs: subprocess.CompletedProcess([], 0, '{"format":{"format_name":"matroska,webm"}}', ""),
    )

    assert probe_duration(tmp_path / "browser-recording.webm", 1.0) is None


def test_decoder_caps_output_before_pcm_expansion(tmp_path: Path, monkeypatch) -> None:
    commands: list[list[str]] = []
    destination = tmp_path / "decoded.wav"

    def fake_run(command: list[str], **_kwargs):
        commands.append(command)
        destination.write_bytes(b"0" * 45)
        return subprocess.CompletedProcess(command, 0, b"", b"")

    monkeypatch.setattr(subprocess, "run", fake_run)
    decode_to_pcm(tmp_path / "browser-recording.webm", destination, 1.0, 61.0)

    assert commands[0][commands[0].index("-t") + 1] == "61.0"

