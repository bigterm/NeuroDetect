package in.neurodetect.assessment.screening;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.assessment.Assessment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "screening_results")
public class ScreeningResult {

	@Id
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "session_id", nullable = false, unique = true)
	private Assessment session;

	@Column(name = "scoring_version", nullable = false, length = 64)
	private String scoringVersion;

	@Column(name = "score", precision = 5, scale = 2)
	private BigDecimal score;

	@Column(name = "interpretation", nullable = false, length = 120)
	private String interpretation;

	@Column(name = "clinical_summary", columnDefinition = "text")
	private String clinicalSummary;

	@Column(name = "domain_scores_json", columnDefinition = "text")
	private String domainScoresJson;

	@Column(name = "clinician_review_status", nullable = false, length = 40)
	private String clinicianReviewStatus;

	@Column(name = "completed_at", nullable = false)
	private Instant completedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected ScreeningResult() {
	}

	public ScreeningResult(
			Assessment session,
			String scoringVersion,
			BigDecimal score,
			String interpretation,
			String clinicalSummary,
			String domainScoresJson,
			String clinicianReviewStatus,
			Instant completedAt) {
		this.id = UUID.randomUUID();
		this.session = session;
		this.scoringVersion = scoringVersion;
		this.score = score;
		this.interpretation = interpretation;
		this.clinicalSummary = clinicalSummary;
		this.domainScoresJson = domainScoresJson;
		this.clinicianReviewStatus = clinicianReviewStatus != null ? clinicianReviewStatus : "UNREVIEWED";
		this.completedAt = completedAt != null ? completedAt : Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public UUID getId() {
		return id;
	}

	public Assessment getSession() {
		return session;
	}

	public String getScoringVersion() {
		return scoringVersion;
	}

	public BigDecimal getScore() {
		return score;
	}

	public String getInterpretation() {
		return interpretation;
	}

	public String getClinicalSummary() {
		return clinicalSummary;
	}

	public String getDomainScoresJson() {
		return domainScoresJson;
	}

	public String getClinicianReviewStatus() {
		return clinicianReviewStatus;
	}

	public void setClinicianReviewStatus(String clinicianReviewStatus) {
		this.clinicianReviewStatus = clinicianReviewStatus;
	}

	public Instant getCompletedAt() {
		return completedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
