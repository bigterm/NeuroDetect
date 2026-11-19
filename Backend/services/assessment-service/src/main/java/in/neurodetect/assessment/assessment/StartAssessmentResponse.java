package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.UUID;

import in.neurodetect.assessment.routing.PolicyStatus;

public record StartAssessmentResponse(
		UUID assessmentId,
		AssessmentStatus status,
		String policyId,
		int policyVersion,
		PolicyStatus clinicalPolicyStatus,
		List<PinnedQuestionnaireResponse> questionnaireVersions,
		long assessmentVersion) {
}
