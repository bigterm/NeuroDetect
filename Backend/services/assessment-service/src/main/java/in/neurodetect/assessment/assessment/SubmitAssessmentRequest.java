package in.neurodetect.assessment.assessment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitAssessmentRequest(
		@NotBlank @Size(max = 128) String idempotencyKey,
		@NotNull Long expectedAssessmentVersion) {
}
