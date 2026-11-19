package in.neurodetect.questionbank.question;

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
@Table(name = "question_localizations")
public class QuestionLocalization {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "question_id", nullable = false)
	private Question question;

	@Column(name = "language_code", nullable = false, length = 12)
	private String languageCode;

	@Column(name = "localized_text", nullable = false, columnDefinition = "text")
	private String localizedText;

	@Enumerated(EnumType.STRING)
	@Column(name = "review_status", nullable = false, length = 30)
	private LocalizationReviewStatus reviewStatus;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected QuestionLocalization() {
	}

	private QuestionLocalization(
			Question question,
			String languageCode,
			String localizedText,
			LocalizationReviewStatus reviewStatus) {
		this.id = UUID.randomUUID();
		this.question = Objects.requireNonNull(question, "question");
		this.languageCode = Objects.requireNonNull(languageCode, "languageCode");
		this.localizedText = Objects.requireNonNull(localizedText, "localizedText");
		this.reviewStatus = Objects.requireNonNull(reviewStatus, "reviewStatus");
	}

	public static QuestionLocalization create(
			Question question,
			String languageCode,
			String localizedText,
			LocalizationReviewStatus reviewStatus) {
		return new QuestionLocalization(question, languageCode, localizedText, reviewStatus);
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

	public Question getQuestion() {
		return question;
	}

	public String getLanguageCode() {
		return languageCode;
	}

	public String getLocalizedText() {
		return localizedText;
	}

	public LocalizationReviewStatus getReviewStatus() {
		return reviewStatus;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
