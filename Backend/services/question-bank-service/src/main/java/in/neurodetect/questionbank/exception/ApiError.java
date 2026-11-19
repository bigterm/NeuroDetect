package in.neurodetect.questionbank.exception;

import java.time.Instant;

public record ApiError(
		String code,
		String message,
		String path,
		String correlationId,
		Instant timestamp) {
}
