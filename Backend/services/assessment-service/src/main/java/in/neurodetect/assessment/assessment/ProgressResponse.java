package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.UUID;

public record ProgressResponse(
		UUID assessmentId,
		AssessmentStatus status,
		long presentedQuestionCount,
		long activeResponseCount,
		List<DomainCoverageResponse> domainCoverage,
		AssessmentResponseView.QuestionReferenceResponse currentQuestion,
		long assessmentVersion) {
}
