package in.neurodetect.assessment.cases;

import java.time.Instant;
import java.util.UUID;

public record AssessmentSubmittedEvent(
		UUID assessmentId,
		String submissionReference,
		UUID participantReference,
		Instant submittedAt,
		String aiPredictedCategory,
		Double aiConfidence,
		Double asdRating,
		Double adhdRating,
		Double asdAdhdRating,
		Double normalRating) {
	public AssessmentSubmittedEvent(
			UUID assessmentId,
			String submissionReference,
			UUID participantReference,
			Instant submittedAt) {
		this(assessmentId, submissionReference, participantReference, submittedAt,
				null, null, null, null, null, null);
	}
}
