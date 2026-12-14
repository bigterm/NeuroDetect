package in.neurodetect.voice.stt;

import java.util.List;

public final class SttDtos {

	private SttDtos() {
	}

	public record SttResponse(
			String transcriptionRequestId,
			String status,
			String text,
			String detectedLanguage,
			String requestedLanguage,
			String model,
			Double durationSeconds,
			Double inferenceSeconds,
			Double processingSeconds,
			Boolean requiresUserConfirmation,
			List<String> warnings) {

		public SttResponse {
			warnings = warnings == null ? List.of() : List.copyOf(warnings);
		}
	}

	public record RawTranscription(
			String text,
			String detectedLanguage,
			String model,
			double inferenceSeconds) {
	}
}
