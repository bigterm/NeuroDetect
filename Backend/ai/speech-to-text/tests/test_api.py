from __future__ import annotations

import io
import threading
import time
import wave
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from fastapi.testclient import TestClient

from stt_service.config import Settings
from stt_service.errors import SttError
from stt_service.main import create_app
from stt_service.model import ModelTranscription


class FakeModel:
    model_identifier = "fake-whisper-small"
    load_seconds = 0.01

    def __init__(self, text: str = "Synthetic spoken answer.", detected_language: str = "en") -> None:
        self.text = text
        self.detected_language = detected_language
        self.paths: list[Path] = []
        self.languages: list[str | None] = []

    def transcribe(self, audio_path: Path, language: str | None) -> ModelTranscription:
        self.paths.append(audio_path)
        self.languages.append(language)
        return ModelTranscription(self.text, self.detected_language)


class SlowModel(FakeModel):
    def transcribe(self, audio_path: Path, language: str | None) -> ModelTranscription:
        time.sleep(0.1)
        return super().transcribe(audio_path, language)


class BlockingModel(FakeModel):
    def __init__(self) -> None:
        super().__init__()
        self.entered = threading.Event()
        self.release = threading.Event()

    def transcribe(self, audio_path: Path, language: str | None) -> ModelTranscription:
        self.entered.set()
        self.release.wait(timeout=2)
        return super().transcribe(audio_path, language)


def settings(tmp_path: Path, **overrides: object) -> Settings:
    values = {
        "model_cache": tmp_path / "model-cache",
        "max_upload_bytes": 1024 * 1024,
        "max_duration_seconds": 2.0,
        "decode_timeout_seconds": 5.0,
        "inference_timeout_seconds": 2.0,
        "max_concurrency": 1,
    }
    values.update(overrides)
    return Settings(**values)


def wav_bytes(seconds: float = 0.2, frequency: int = 440) -> bytes:
    output = io.BytesIO()
    sample_rate = 16_000
    with wave.open(output, "wb") as recording:
        recording.setnchannels(1)
        recording.setsampwidth(2)
        recording.setframerate(sample_rate)
        frames = bytearray()
        for index in range(max(1, int(seconds * sample_rate))):
            sample = int(8000 * (1 if (index * frequency // sample_rate) % 2 == 0 else -1))
            frames.extend(sample.to_bytes(2, byteorder="little", signed=True))
        recording.writeframes(bytes(frames))
    return output.getvalue()


def upload(client: TestClient, payload: bytes | None = None, **fields: str):
    data = {
        "clientRequestId": "voice-test-001",
        "languageHint": "auto",
        "task": "transcribe",
        **fields,
    }
    return client.post(
        "/transcribe",
        data=data,
        files={"audio": ("synthetic.wav", wav_bytes() if payload is None else payload, "audio/wav")},
    )


def test_health_reports_loaded_model_and_limits(tmp_path: Path) -> None:
    fake = FakeModel()
    with TestClient(create_app(settings(tmp_path), lambda _: fake)) as client:
        response = client.get("/health")
    assert response.status_code == 200
    assert response.json() == {
        "status": "UP",
        "modelReady": True,
        "model": "fake-whisper-small",
        "device": "cpu",
        "computeType": "int8",
        "maxDurationSeconds": 2.0,
        "maxUploadBytes": 1048576,
        "modelLoadSeconds": 0.01,
    }


def test_valid_audio_returns_editable_unconfirmed_transcript_and_cleans_temp_files(tmp_path: Path) -> None:
    fake = FakeModel("My child sometimes loses focus.", "en")
    with TestClient(create_app(settings(tmp_path), lambda _: fake)) as client:
        response = upload(client)
    assert response.status_code == 200
    assert response.json() == {
        "transcriptionRequestId": "voice-test-001",
        "status": "TRANSCRIBED",
        "text": "My child sometimes loses focus.",
        "detectedLanguage": "en",
        "requestedLanguage": "auto",
        "model": "fake-whisper-small",
        "durationSeconds": 0.2,
        "inferenceSeconds": response.json()["inferenceSeconds"],
        "processingSeconds": response.json()["processingSeconds"],
        "requiresUserConfirmation": True,
        "warnings": [],
    }
    assert fake.paths and not fake.paths[0].exists()


def test_hindi_and_hinglish_hints_use_whispers_hindi_code_without_transliteration(tmp_path: Path) -> None:
    fake = FakeModel("मेरा बच्चा कभी-कभी ध्यान नहीं दे पाता।", "hi")
    with TestClient(create_app(settings(tmp_path), lambda _: fake)) as client:
        hindi = upload(client, languageHint="hi")
        hinglish = upload(client, clientRequestId="voice-test-002", languageHint="hi-Latn")
    assert hindi.json()["text"].startswith("मेरा बच्चा")
    assert hinglish.json()["requestedLanguage"] == "hi-Latn"
    assert fake.languages == ["hi", "hi"]


def test_empty_invalid_spoofed_and_oversized_uploads_are_rejected(tmp_path: Path) -> None:
    fake = FakeModel()
    with TestClient(create_app(settings(tmp_path, max_upload_bytes=128), lambda _: fake)) as client:
        empty = upload(client, b"")
        spoofed = upload(client, b"not a wave file")
        unsupported = client.post(
            "/transcribe",
            data={"clientRequestId": "voice-test-003", "languageHint": "auto"},
            files={"audio": ("synthetic.txt", b"plain text", "text/plain")},
        )
        oversized = upload(client, wav_bytes(0.2))
    assert empty.status_code == 400 and empty.json()["code"] == "EMPTY_AUDIO"
    assert spoofed.status_code == 415 and spoofed.json()["code"] == "INVALID_AUDIO_FORMAT"
    assert unsupported.status_code == 415 and unsupported.json()["code"] == "INVALID_AUDIO_FORMAT"
    assert oversized.status_code == 413 and oversized.json()["code"] == "AUDIO_TOO_LARGE"
    assert not fake.paths


def test_duration_limit_and_no_speech_are_enforced(tmp_path: Path) -> None:
    empty_model = FakeModel(text="")
    with TestClient(
        create_app(settings(tmp_path, max_duration_seconds=0.1), lambda _: empty_model)
    ) as client:
        too_long = upload(client, wav_bytes(0.2))
    assert too_long.status_code == 413
    assert too_long.json()["code"] == "AUDIO_TOO_LONG"

    with TestClient(create_app(settings(tmp_path), lambda _: empty_model)) as client:
        no_speech = upload(client)
    assert no_speech.status_code == 422
    assert no_speech.json()["code"] == "NO_SPEECH_DETECTED"


def test_model_unavailable_and_inference_timeout_return_safe_errors(tmp_path: Path) -> None:
    def unavailable(_: Settings):
        raise RuntimeError("synthetic model load failure at /private/path")

    with TestClient(create_app(settings(tmp_path), unavailable)) as client:
        health = client.get("/health")
        response = upload(client)
    assert health.json()["status"] == "DEGRADED"
    assert response.status_code == 503
    assert response.json()["code"] == "STT_MODEL_UNAVAILABLE"
    assert "/private/path" not in response.text

    with TestClient(
        create_app(settings(tmp_path, inference_timeout_seconds=0.01), lambda _: SlowModel())
    ) as client:
        timeout = upload(client)
    assert timeout.status_code == 504
    assert timeout.json()["code"] == "STT_TIMEOUT"


def test_concurrent_request_is_bounded(tmp_path: Path) -> None:
    blocking = BlockingModel()
    with TestClient(create_app(settings(tmp_path), lambda _: blocking)) as client:
        with ThreadPoolExecutor(max_workers=2) as executor:
            first = executor.submit(upload, client)
            assert blocking.entered.wait(timeout=1)
            second = upload(client, clientRequestId="voice-test-002")
            blocking.release.set()
            first_response = first.result(timeout=2)
    assert first_response.status_code == 200
    assert second.status_code == 429
    assert second.json()["code"] == "STT_BUSY"


def test_decoder_failure_is_sanitized(tmp_path: Path, monkeypatch) -> None:
    def fail_decode(*_args, **_kwargs):
        raise SttError("AUDIO_DECODE_FAILED", "The recording could not be decoded as audio.", 422)

    monkeypatch.setattr("stt_service.main.decode_to_pcm", fail_decode)
    with TestClient(create_app(settings(tmp_path), lambda _: FakeModel())) as client:
        response = upload(client)
    assert response.status_code == 422
    assert response.json()["code"] == "AUDIO_DECODE_FAILED"

