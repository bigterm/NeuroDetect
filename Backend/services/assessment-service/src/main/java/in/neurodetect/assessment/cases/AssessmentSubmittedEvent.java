package in.neurodetect.assessment.cases;

import java.time.Instant;
import java.util.UUID;

public record AssessmentSubmittedEvent(
		UUID assessmentId,
		String submissionReference,
		UUID participantReference,
		Instant submittedAt) {}
