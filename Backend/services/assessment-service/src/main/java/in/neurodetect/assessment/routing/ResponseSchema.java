package in.neurodetect.assessment.routing;

import java.util.Locale;
import java.util.Set;

import in.neurodetect.assessment.assessment.AnswerStatus;

public record ResponseSchema(
		String responseFormat,
		Set<String> allowedValues,
		boolean notApplicableAllowed) {

	public ResponseSchema {
		allowedValues = allowedValues.stream()
				.map(value -> value.toUpperCase(Locale.ROOT))
				.collect(java.util.stream.Collectors.toUnmodifiableSet());
	}

	public String validateAndNormalize(AnswerStatus status, String value) {
		if (status == AnswerStatus.ANSWERED) {
			if (value == null || value.isBlank()) {
				throw new IllegalArgumentException("A confirmed normalized answer is required");
			}
			String normalized = value.trim().toUpperCase(Locale.ROOT);
			if (!allowedValues.contains(normalized)) {
				throw new IllegalArgumentException("The normalized answer is not allowed by the response schema");
			}
			return normalized;
		}
		if (value != null) {
			throw new IllegalArgumentException("Only ANSWERED responses may contain a normalized value");
		}
		if (status == AnswerStatus.NOT_APPLICABLE && !notApplicableAllowed) {
			throw new IllegalArgumentException("NOT_APPLICABLE is not permitted for this question");
		}
		return null;
	}
}
