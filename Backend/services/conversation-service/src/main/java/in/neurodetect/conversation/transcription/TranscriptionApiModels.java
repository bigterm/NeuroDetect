package in.neurodetect.conversation.transcription;

import java.util.List;
import java.util.UUID;

public final class TranscriptionApiModels {

	private TranscriptionApiModels() {
	}

	public record Transcript(
			String text,
			String detectedLanguage,
			boolean editable) {
	}

	public record TranscriptionResponse(
			UUID conversationId,
			String transcriptionRequestId,
			String status,
			Transcript transcript,
			String requestedLanguage,
			String model,
			double durationSeconds,
			double inferenceSeconds,
			double processingSeconds,
			boolean requiresUserConfirmation,
			List<String> warnings) {
	}
}

