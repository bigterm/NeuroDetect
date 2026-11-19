package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.routing.PolicyStatus;

public record AssessmentResponseView(
		UUID assessmentId,
		UUID participantReference,
		RespondentType respondentType,
		AssessmentStatus status,
		Integer ageMonths,
		String district,
		Integer firstConcernAgeMonths,
		Set<PresentingConcern> presentingConcerns,
		String policyId,
		int policyVersion,
		PolicyStatus clinicalPolicyStatus,
		List<PinnedQuestionnaireResponse> questionnaireVersions,
		QuestionReferenceResponse currentQuestion,
		long assessmentVersion,
		Instant createdAt,
		Instant updatedAt,
		Instant submittedAt) {

	public record QuestionReferenceResponse(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion) {
	}
}
