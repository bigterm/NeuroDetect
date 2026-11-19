package in.neurodetect.questionbank.question;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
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
@Table(name = "questions")
public class Question {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "questionnaire_version_id", nullable = false)
	private QuestionnaireVersion questionnaireVersion;

	@Column(name = "canonical_question_id", nullable = false, length = 64)
	private String canonicalQuestionId;

	@Column(name = "source_question_number", nullable = false)
	private int sourceQuestionNumber;

	@Column(name = "source_document", nullable = false, length = 300)
	private String sourceDocument;

	@Column(name = "original_text", nullable = false, columnDefinition = "text")
	private String originalText;

	@Column(name = "source_language", nullable = false, length = 12)
	private String sourceLanguage;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "primary_domain", length = 100)
	private String primaryDomain;

	@Column(name = "response_format", length = 50)
	private String responseFormat;

	@Enumerated(EnumType.STRING)
	@Column(name = "clinical_review_status", nullable = false, length = 30)
	private ClinicalReviewStatus clinicalReviewStatus;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Question() {
	}

	private Question(
			QuestionnaireVersion questionnaireVersion,
			String canonicalQuestionId,
			int sourceQuestionNumber,
			String sourceDocument,
			String originalText,
			String sourceLanguage,
			int displayOrder,
			String primaryDomain,
			String responseFormat,
			ClinicalReviewStatus clinicalReviewStatus) {
		this.id = UUID.randomUUID();
		this.questionnaireVersion = Objects.requireNonNull(questionnaireVersion, "questionnaireVersion");
		this.canonicalQuestionId = Objects.requireNonNull(canonicalQuestionId, "canonicalQuestionId");
		this.sourceQuestionNumber = sourceQuestionNumber;
		this.sourceDocument = Objects.requireNonNull(sourceDocument, "sourceDocument");
		this.originalText = Objects.requireNonNull(originalText, "originalText");
		this.sourceLanguage = Objects.requireNonNull(sourceLanguage, "sourceLanguage");
		this.displayOrder = displayOrder;
		this.primaryDomain = primaryDomain;
		this.responseFormat = responseFormat;
		this.clinicalReviewStatus = Objects.requireNonNull(clinicalReviewStatus, "clinicalReviewStatus");
	}

	public static Question create(
			QuestionnaireVersion questionnaireVersion,
			String canonicalQuestionId,
			int sourceQuestionNumber,
			String sourceDocument,
			String originalText,
			String sourceLanguage,
			int displayOrder,
			String primaryDomain,
			String responseFormat,
			ClinicalReviewStatus clinicalReviewStatus) {
		return new Question(
				questionnaireVersion,
				canonicalQuestionId,
				sourceQuestionNumber,
				sourceDocument,
				originalText,
				sourceLanguage,
				displayOrder,
				primaryDomain,
				responseFormat,
				clinicalReviewStatus);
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

	public QuestionnaireVersion getQuestionnaireVersion() {
		return questionnaireVersion;
	}

	public String getCanonicalQuestionId() {
		return canonicalQuestionId;
	}

	public int getSourceQuestionNumber() {
		return sourceQuestionNumber;
	}

	public String getSourceDocument() {
		return sourceDocument;
	}

	public String getOriginalText() {
		return originalText;
	}

	public String getSourceLanguage() {
		return sourceLanguage;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public String getPrimaryDomain() {
		return primaryDomain;
	}

	public String getResponseFormat() {
		return responseFormat;
	}

	public ClinicalReviewStatus getClinicalReviewStatus() {
		return clinicalReviewStatus;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
