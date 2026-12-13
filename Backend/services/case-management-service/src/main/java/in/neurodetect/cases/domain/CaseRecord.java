package in.neurodetect.cases.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "cases")
public class CaseRecord {

	@Id
	private UUID id;

	@Column(name = "case_reference", nullable = false, unique = true, length = 64)
	private String caseReference;

	@Column(name = "assessment_id", nullable = false, unique = true)
	private UUID assessmentId;

	@Column(name = "submission_reference", nullable = false, length = 128)
	private String submissionReference;

	@Column(name = "child_reference", nullable = false)
	private UUID childReference;

	@Column(name = "caregiver_reference", nullable = false, length = 128)
	private String caregiverReference;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private CaseStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private Long version;

	protected CaseRecord() {}

	public CaseRecord(
			UUID id,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			UUID childReference,
			String caregiverReference,
			CaseStatus status,
			Instant createdAt,
			Instant updatedAt) {
		this.id = Objects.requireNonNull(id, "id");
		this.caseReference = Objects.requireNonNull(caseReference, "caseReference");
		this.assessmentId = Objects.requireNonNull(assessmentId, "assessmentId");
		this.submissionReference = Objects.requireNonNull(submissionReference, "submissionReference");
		this.childReference = Objects.requireNonNull(childReference, "childReference");
		this.caregiverReference = Objects.requireNonNull(caregiverReference, "caregiverReference");
		this.status = Objects.requireNonNull(status, "status");
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
		this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
		this.version = null;
	}

	public UUID getId() { return id; }
	public String getCaseReference() { return caseReference; }
	public UUID getAssessmentId() { return assessmentId; }
	public String getSubmissionReference() { return submissionReference; }
	public UUID getChildReference() { return childReference; }
	public String getCaregiverReference() { return caregiverReference; }
	public CaseStatus getStatus() { return status; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public Long getVersion() { return version != null ? version : 0L; }

	public void updateStatus(CaseStatus newStatus, Instant when) {
		this.status = Objects.requireNonNull(newStatus, "newStatus");
		this.updatedAt = Objects.requireNonNull(when, "when");
	}
}
