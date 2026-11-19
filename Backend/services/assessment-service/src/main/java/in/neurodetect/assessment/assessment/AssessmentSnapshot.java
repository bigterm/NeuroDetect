package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "assessment_snapshots")
public class AssessmentSnapshot {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false, unique = true)
	private UUID assessmentId;

	@Column(name = "snapshot_payload", nullable = false, columnDefinition = "text")
	private String snapshotPayload;

	@Column(name = "snapshot_sha256", nullable = false, length = 64)
	private String snapshotSha256;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AssessmentSnapshot() {
	}

	public static AssessmentSnapshot create(
			UUID assessmentId,
			String snapshotPayload,
			String snapshotSha256,
			Instant createdAt) {
		AssessmentSnapshot snapshot = new AssessmentSnapshot();
		snapshot.id = UUID.randomUUID();
		snapshot.assessmentId = assessmentId;
		snapshot.snapshotPayload = snapshotPayload;
		snapshot.snapshotSha256 = snapshotSha256;
		snapshot.createdAt = createdAt;
		return snapshot;
	}

	public UUID getId() {
		return id;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public String getSnapshotPayload() {
		return snapshotPayload;
	}

	public String getSnapshotSha256() {
		return snapshotSha256;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
