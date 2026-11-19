package in.neurodetect.assessment.assessment;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SkipQuestionRequest(
		@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9-]{2,99}") String questionId,
		@NotBlank @Pattern(regexp = "[A-Z][A-Z0-9_]{2,99}") String questionnaireCode,
		@Min(1) int questionnaireVersion,
		@NotBlank @Size(max = 128) String idempotencyKey,
		@NotNull Long expectedAssessmentVersion) {
}
