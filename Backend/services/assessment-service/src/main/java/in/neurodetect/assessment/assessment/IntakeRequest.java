package in.neurodetect.assessment.assessment;

import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record IntakeRequest(
		@NotNull @Min(0) @Max(216) Integer ageMonths,
		@NotBlank @Size(max = 120) String district,
		@NotNull @Min(0) @Max(216) Integer firstConcernAgeMonths,
		@NotEmpty Set<@NotNull PresentingConcern> presentingConcerns,
		@NotNull Long expectedAssessmentVersion) {
}
