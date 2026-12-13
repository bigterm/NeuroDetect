package in.neurodetect.conversation.exception;

import java.time.Instant;

public record ApiError(
		String code,
		String message,
		String path,
		String correlationId,
		Instant timestamp) {
}
