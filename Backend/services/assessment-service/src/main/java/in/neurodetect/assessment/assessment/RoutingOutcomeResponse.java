package in.neurodetect.assessment.assessment;

import java.util.UUID;

import in.neurodetect.assessment.routing.DecisionType;
import in.neurodetect.assessment.routing.PolicyStatus;

public record RoutingOutcomeResponse(
		UUID assessmentId,
		DecisionType decision,
		QuestionResponse question,
		AssessmentStatus assessmentStatus,
		String routingReason,
		PolicyStatus clinicalPolicyStatus,
		long assessmentVersion) {
}
