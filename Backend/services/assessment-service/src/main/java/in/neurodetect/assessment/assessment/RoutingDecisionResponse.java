package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.routing.DecisionType;

public record RoutingDecisionResponse(
		UUID decisionId,
		int sequence,
		DecisionType decision,
		AssessmentResponseView.QuestionReferenceResponse selectedQuestion,
		UUID triggeringResponseRevisionId,
		String explanationCode,
		String policyId,
		int policyVersion,
		Instant createdAt) {
}
