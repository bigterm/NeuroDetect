package in.neurodetect.conversation.synthesis;

public final class TtsModels {

	private TtsModels() {
	}

	public record TtsRequest(String text, String language, String synthesisRequestId) {
	}

	public record TtsAudio(
			byte[] content,
			String contentType,
			String model,
			String language,
			double durationSeconds,
			double inferenceSeconds) {
	}

	public record QuestionAudio(TtsAudio audio, boolean cacheHit) {
	}
}

