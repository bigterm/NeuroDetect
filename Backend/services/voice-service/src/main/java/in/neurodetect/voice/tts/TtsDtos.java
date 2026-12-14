package in.neurodetect.voice.tts;

import jakarta.validation.constraints.NotBlank;

public final class TtsDtos {

	private TtsDtos() {
	}

	public record TtsRequest(
			@NotBlank String text,
			String language,
			String synthesisRequestId) {
	}

	public record SynthesizedAudio(
			byte[] wavBytes,
			String model,
			String language,
			double durationSeconds,
			double inferenceSeconds,
			boolean cacheHit) {
	}

	public record CacheStats(
			int memoryEntries,
			long hits,
			long misses,
			String cacheDirectory) {
	}
}
