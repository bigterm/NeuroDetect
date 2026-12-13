package in.neurodetect.questionbank.questionnaire;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "questionnaire_versions")
public class QuestionnaireVersion {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "questionnaire_id", nullable = false)
	private Questionnaire questionnaire;

	@Column(name = "version_number", nullable = false)
	private int versionNumber;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private QuestionnaireVersionStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(columnDefinition = "text")
	private String notes;

	@Column(name = "scoring_config", columnDefinition = "text")
	private String scoringConfig;

	protected QuestionnaireVersion() {
	}

	private QuestionnaireVersion(
			Questionnaire questionnaire,
			int versionNumber,
			QuestionnaireVersionStatus status,
			String notes) {
		this.id = UUID.randomUUID();
		this.questionnaire = Objects.requireNonNull(questionnaire, "questionnaire");
		this.versionNumber = versionNumber;
		this.status = Objects.requireNonNull(status, "status");
		this.notes = notes;
	}

	public static QuestionnaireVersion createDraft(Questionnaire questionnaire, int versionNumber, String notes) {
		return new QuestionnaireVersion(questionnaire, versionNumber, QuestionnaireVersionStatus.DRAFT, notes);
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

	public void moveToReview() {
		if (status != QuestionnaireVersionStatus.DRAFT) {
			throw new IllegalStateException("Only a draft questionnaire version can move to review");
		}
		status = QuestionnaireVersionStatus.IN_REVIEW;
	}

	public void publish(Instant publicationTime) {
		if (status != QuestionnaireVersionStatus.IN_REVIEW) {
			throw new IllegalStateException("Only an in-review questionnaire version can be published");
		}
		status = QuestionnaireVersionStatus.PUBLISHED;
		publishedAt = Objects.requireNonNull(publicationTime, "publicationTime");
	}

	public void archive() {
		if (status != QuestionnaireVersionStatus.PUBLISHED) {
			throw new IllegalStateException("Only a published questionnaire version can be archived");
		}
		status = QuestionnaireVersionStatus.ARCHIVED;
	}

	public String getScoringConfig() {
		return scoringConfig;
	}

	public void setScoringConfig(String scoringConfig) {
		this.scoringConfig = scoringConfig;
	}

	public UUID getId() {
		return id;
	}

	public Questionnaire getQuestionnaire() {
		return questionnaire;
	}

	public int getVersionNumber() {
		return versionNumber;
	}

	public QuestionnaireVersionStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getPublishedAt() {
		return publishedAt;
	}

	public String getNotes() {
		return notes;
	}
}
