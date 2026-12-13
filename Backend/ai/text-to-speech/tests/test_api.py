from __future__ import annotations

import io
import time
import wave
from pathlib import Path

from fastapi.testclient import TestClient

from tts_service.config import Settings
from tts_service.main import create_app
from tts_service.model import SynthesizedAudio


class FakeSynthesizer:
    load_seconds = 0.01
    models = {"en": "fake-en", "hi": "fake-hi"}

    def synthesize(self, text: str, language: str) -> SynthesizedAudio:
        output = io.BytesIO()
        with wave.open(output, "wb") as wav_file:
            wav_file.setnchannels(1)
            wav_file.setsampwidth(2)
            wav_file.setframerate(16_000)
            wav_file.writeframes(b"\0\0" * 1600)
        return SynthesizedAudio(output.getvalue(), 16_000, 0.1, self.models["hi" if language.startswith("hi") else "en"])


class SlowSynthesizer(FakeSynthesizer):
    def synthesize(self, text: str, language: str) -> SynthesizedAudio:
        time.sleep(0.1)
        return super().synthesize(text, language)


def settings(tmp_path: Path, **overrides: object) -> Settings:
    values = {"model_cache": tmp_path, "max_text_characters": 100, "inference_timeout_seconds": 1.0}
    values.update(overrides)
    return Settings(**values)


def test_health_and_real_wav_contract(tmp_path: Path) -> None:
    with TestClient(create_app(settings(tmp_path), lambda _: FakeSynthesizer())) as client:
        health = client.get("/health")
        response = client.post("/synthesize", json={
            "text": "Synthetic question?", "language": "en", "synthesisRequestId": "tts-001"
        })
    assert health.json()["modelReady"] is True
    assert response.status_code == 200
    assert response.headers["content-type"] == "audio/wav"
    assert response.headers["x-tts-model"] == "fake-en"
    assert response.content.startswith(b"RIFF")


def test_hindi_and_hinglish_use_hindi_voice(tmp_path: Path) -> None:
    with TestClient(create_app(settings(tmp_path), lambda _: FakeSynthesizer())) as client:
        hindi = client.post("/synthesize", json={
            "text": "क्या बच्चा ध्यान देता है?", "language": "hi", "synthesisRequestId": "tts-hi"
        })
        hinglish = client.post("/synthesize", json={
            "text": "Kya baccha dhyan deta hai?", "language": "hi-Latn", "synthesisRequestId": "tts-hinglish"
        })
    assert hindi.headers["x-tts-model"] == "fake-hi"
    assert hinglish.headers["x-tts-model"] == "fake-hi"


def test_input_validation_and_model_unavailable_are_safe(tmp_path: Path) -> None:
    with TestClient(create_app(settings(tmp_path), lambda _: FakeSynthesizer())) as client:
        too_long = client.post("/synthesize", json={
            "text": "x" * 101, "language": "en", "synthesisRequestId": "tts-long"
        })
        unsupported = client.post("/synthesize", json={
            "text": "Bonjour", "language": "fr", "synthesisRequestId": "tts-fr"
        })
    assert too_long.status_code == 400
    assert unsupported.status_code == 422

    def unavailable(_: Settings):
        raise RuntimeError("private model path")

    with TestClient(create_app(settings(tmp_path), unavailable)) as client:
        response = client.post("/synthesize", json={
            "text": "Question?", "language": "en", "synthesisRequestId": "tts-down"
        })
    assert response.status_code == 503
    assert "private model path" not in response.text


def test_timeout_is_bounded(tmp_path: Path) -> None:
    configured = settings(tmp_path, inference_timeout_seconds=0.01)
    with TestClient(create_app(configured, lambda _: SlowSynthesizer())) as client:
        response = client.post("/synthesize", json={
            "text": "Question?", "language": "en", "synthesisRequestId": "tts-timeout"
        })
    assert response.status_code == 504
    assert response.json()["code"] == "TTS_TIMEOUT"
