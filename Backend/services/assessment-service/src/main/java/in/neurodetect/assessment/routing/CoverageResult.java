package in.neurodetect.assessment.routing;

import in.neurodetect.assessment.assessment.DomainCoverageStatus;

public record CoverageResult(
		DomainCode domain,
		DomainCoverageStatus status,
		int resolvedQuestionCount,
		int applicableQuestionCount) {
}
