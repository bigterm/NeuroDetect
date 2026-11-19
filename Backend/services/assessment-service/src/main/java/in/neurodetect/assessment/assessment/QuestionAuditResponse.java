package in.neurodetect.assessment.assessment;

import in.neurodetect.assessment.routing.DomainCode;

public record QuestionAuditResponse(
		String questionId,
		String questionnaireCode,
		int questionnaireVersion,
		DomainCode domain,
		QuestionAdministrationStatus administrationStatus,
		PresentationStatus presentationStatus,
		boolean currentlyEligible,
		String eligibilityReason) {
}
