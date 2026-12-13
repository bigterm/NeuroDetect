package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

public record AssessmentSnapshotView(
		UUID id,
		UUID assessmentId,
		String snapshotPayload,
		String snapshotSha256,
		Instant createdAt) {}
