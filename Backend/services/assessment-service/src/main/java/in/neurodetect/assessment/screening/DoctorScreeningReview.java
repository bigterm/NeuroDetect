package in.neurodetect.assessment.screening;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.assessment.Assessment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "doctor_screening_reviews")
public class DoctorScreeningReview {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_id", nullable = false)
	private Assessment session;

	@Column(name = "doctor_reference", nullable = false, length = 128)
	private String doctorReference;

	@Column(name = "doctor_name", length = 200)
	private String doctorName;

	@Column(name = "clinical_notes", nullable = false, columnDefinition = "text")
	private String clinicalNotes;

	@Column(name = "review_decision", nullable = false, length = 50)
	private String reviewDecision;

	@Column(name = "reviewed_at", nullable = false)
	private Instant reviewedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected DoctorScreeningReview() {
	}

	public DoctorScreeningReview(
			Assessment session,
			String doctorReference,
			String doctorName,
			String clinicalNotes,
			String reviewDecision) {
		this.id = UUID.randomUUID();
		this.session = session;
		this.doctorReference = doctorReference;
		this.doctorName = doctorName;
		this.clinicalNotes = clinicalNotes;
		this.reviewDecision = reviewDecision;
		this.reviewedAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		Instant now = Instant.now();
		if (reviewedAt == null) {
			reviewedAt = now;
		}
		if (createdAt == null) {
			createdAt = now;
		}
	}

	public UUID getId() {
		return id;
	}

	public Assessment getSession() {
		return session;
	}

	public String getDoctorReference() {
		return doctorReference;
	}

	public String getDoctorName() {
		return doctorName;
	}

	public String getClinicalNotes() {
		return clinicalNotes;
	}

	public String getReviewDecision() {
		return reviewDecision;
	}

	public Instant getReviewedAt() {
		return reviewedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
