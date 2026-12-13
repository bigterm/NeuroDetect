from __future__ import annotations

import argparse
import json
import subprocess
from pathlib import Path
from time import perf_counter

import psutil

from stt_service.config import Settings
from stt_service.model import FasterWhisperModel


def duration(path: Path) -> float:
    completed = subprocess.run(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(path),
        ],
        check=True,
        capture_output=True,
        text=True,
        timeout=10,
    )
    return float(completed.stdout.strip())


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("audio", nargs="+", type=Path)
    parser.add_argument("--language", default=None)
    arguments = parser.parse_args()

    process = psutil.Process()
    before_mb = process.memory_info().rss / 1024 / 1024
    model = FasterWhisperModel(Settings.from_environment())
    loaded_mb = process.memory_info().rss / 1024 / 1024
    observations = []
    for audio_path in arguments.audio:
        audio_seconds = duration(audio_path)
        started = perf_counter()
        result = model.transcribe(audio_path, arguments.language)
        inference_seconds = perf_counter() - started
        observations.append(
            {
                "file": audio_path.name,
                "audioSeconds": round(audio_seconds, 3),
                "inferenceSeconds": round(inference_seconds, 3),
                "realTimeFactor": round(inference_seconds / audio_seconds, 3),
                "detectedLanguage": result.detected_language,
                "text": result.text,
                "rssMb": round(process.memory_info().rss / 1024 / 1024, 1),
            }
        )
    print(
        json.dumps(
            {
                "model": model.model_identifier,
                "device": Settings.from_environment().device,
                "computeType": Settings.from_environment().compute_type,
                "modelLoadSeconds": round(model.load_seconds, 3),
                "rssBeforeLoadMb": round(before_mb, 1),
                "rssAfterLoadMb": round(loaded_mb, 1),
                "observations": observations,
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()

