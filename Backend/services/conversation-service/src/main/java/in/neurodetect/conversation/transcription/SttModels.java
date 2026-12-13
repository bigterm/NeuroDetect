package in.neurodetect.conversation.transcription;

import java.util.List;

public final class SttModels {

	private SttModels() {
	}

	public record SttRequest(
			byte[] audio,
			String filename,
			String contentType,
			String clientRequestId,
			String languageHint) {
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
	}
}

