package in.neurodetect.assessment.assessment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AnswerCorrectionRequest(
		@NotNull AnswerStatus answerStatus,
		@Size(max = 200) String normalizedAnswer,
		@Size(max = 2000) String originalResponseText,
		@NotNull AnswerSource answerSource,
		@NotBlank @Size(max = 128) String idempotencyKey,
		@NotNull Long expectedAssessmentVersion) {
}
