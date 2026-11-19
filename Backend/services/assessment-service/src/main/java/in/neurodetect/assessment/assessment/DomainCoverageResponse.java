package in.neurodetect.assessment.assessment;

import in.neurodetect.assessment.routing.DomainCode;

public record DomainCoverageResponse(
		DomainCode domain,
		DomainCoverageStatus status,
		int resolvedQuestionCount,
		int applicableQuestionCount) {
}
