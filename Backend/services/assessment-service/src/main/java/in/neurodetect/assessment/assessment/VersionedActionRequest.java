package in.neurodetect.assessment.assessment;

import jakarta.validation.constraints.NotNull;

public record VersionedActionRequest(@NotNull Long expectedAssessmentVersion) {
}
