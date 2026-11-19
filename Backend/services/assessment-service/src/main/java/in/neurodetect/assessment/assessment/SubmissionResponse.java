package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

public record SubmissionResponse(
		UUID assessmentId,
		UUID snapshotId,
		String snapshotSha256,
		AssessmentStatus status,
		Instant submittedAt,
		long assessmentVersion) {
}
