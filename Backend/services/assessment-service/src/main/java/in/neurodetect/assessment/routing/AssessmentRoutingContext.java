package in.neurodetect.assessment.routing;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.PresentingConcern;

public record AssessmentRoutingContext(
		UUID assessmentId,
		Integer ageMonths,
		Set<PresentingConcern> presentingConcerns,
		Map<String, RoutingAnswer> answers) {

	public boolean intakeComplete() {
		return ageMonths != null && presentingConcerns != null && !presentingConcerns.isEmpty();
	}
}
