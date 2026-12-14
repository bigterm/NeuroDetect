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

	@Column(name = "ai_predicted_category", length = 40)
	private String aiPredictedCategory;

	@Column(name = "ai_confidence")
	private Double aiConfidence;

	@Column(name = "asd_rating")
	private Double asdRating;

	@Column(name = "adhd_rating")
	private Double adhdRating;

	@Column(name = "asd_adhd_rating")
	private Double asdAdhdRating;

	@Column(name = "normal_rating")
	private Double normalRating;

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
	public String getAiPredictedCategory() { return aiPredictedCategory; }
	public Double getAiConfidence() { return aiConfidence; }
	public Double getAsdRating() { return asdRating; }
	public Double getAdhdRating() { return adhdRating; }
	public Double getAsdAdhdRating() { return asdAdhdRating; }
	public Double getNormalRating() { return normalRating; }

	public void setAiSummary(
			String aiPredictedCategory,
			Double aiConfidence,
			Double asdRating,
			Double adhdRating,
			Double asdAdhdRating,
			Double normalRating) {
		this.aiPredictedCategory = aiPredictedCategory;
		this.aiConfidence = aiConfidence;
		this.asdRating = asdRating;
		this.adhdRating = adhdRating;
		this.asdAdhdRating = asdAdhdRating;
		this.normalRating = normalRating;
	}

	public void updateStatus(CaseStatus newStatus, Instant when) {
		this.status = Objects.requireNonNull(newStatus, "newStatus");
		this.updatedAt = Objects.requireNonNull(when, "when");
	}
}
