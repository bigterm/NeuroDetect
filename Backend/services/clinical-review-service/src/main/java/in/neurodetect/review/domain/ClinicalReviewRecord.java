package in.neurodetect.review.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "clinical_reviews")
public class ClinicalReviewRecord implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "case_id", nullable = false, unique = true)
	private UUID caseId;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "doctor_reference", nullable = false, length = 128)
	private String doctorReference;

	@Enumerated(EnumType.STRING)
	@Column(name = "review_status", nullable = false, length = 32)
	private ReviewStatus reviewStatus;

	@Version
	private Long version;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "approved_at")
	private Instant approvedAt;

	@Column(name = "approved_by", length = 128)
	private String approvedBy;

	@Column(name = "released_at")
	private Instant releasedAt;

	@Column(name = "released_by", length = 128)
	private String releasedBy;

	@Transient
	private boolean isNewEntity = false;

	protected ClinicalReviewRecord() {
	}

	public ClinicalReviewRecord(
			UUID id,
			UUID caseId,
			UUID assessmentId,
			String doctorReference,
			ReviewStatus reviewStatus,
			Instant createdAt,
			Instant updatedAt) {
		this.id = id;
		this.caseId = caseId;
		this.assessmentId = assessmentId;
		this.doctorReference = doctorReference;
		this.reviewStatus = reviewStatus;
		this.version = null;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		this.isNewEntity = true;
	}

	@Override
	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return isNewEntity || version == null;
	}

	public void markNotNew() {
		this.isNewEntity = false;
	}

	public UUID getCaseId() {
		return caseId;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public String getDoctorReference() {
		return doctorReference;
	}

	public void setDoctorReference(String doctorReference) {
		this.doctorReference = doctorReference;
	}

	public ReviewStatus getReviewStatus() {
		return reviewStatus;
	}

	public void setReviewStatus(ReviewStatus reviewStatus) {
		this.reviewStatus = reviewStatus;
	}

	public Long getVersion() {
		return version != null ? version : 0L;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}

	public Instant getApprovedAt() {
		return approvedAt;
	}

	public void setApprovedAt(Instant approvedAt) {
		this.approvedAt = approvedAt;
	}

	public String getApprovedBy() {
		return approvedBy;
	}

	public void setApprovedBy(String approvedBy) {
		this.approvedBy = approvedBy;
	}

	public Instant getReleasedAt() {
		return releasedAt;
	}

	public void setReleasedAt(Instant releasedAt) {
		this.releasedAt = releasedAt;
	}

	public String getReleasedBy() {
		return releasedBy;
	}

	public void setReleasedBy(String releasedBy) {
		this.releasedBy = releasedBy;
	}
}
