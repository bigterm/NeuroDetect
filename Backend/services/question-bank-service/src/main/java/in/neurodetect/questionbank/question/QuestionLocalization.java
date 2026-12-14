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

	@Column(name = "voice_readable_text", columnDefinition = "text")
	private String voiceReadableText;

	@Column(name = "approved_help_text", columnDefinition = "text")
	private String approvedHelpText;

	@Column(name = "example_text", columnDefinition = "text")
	private String exampleText;

	@Column(name = "simplified_text", columnDefinition = "text")
	private String simplifiedText;

	@Column(name = "translation_provenance", length = 50)
	private String translationProvenance;

	@Column(name = "translated_by", length = 100)
	private String translatedBy;

	@Column(name = "reviewed_by", length = 100)
	private String reviewedBy;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "clinical_approval_reference", length = 100)
	private String clinicalApprovalReference;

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
		this.translationProvenance = "CLINICAL_TRANSLATION";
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

	public void setLocalizedText(String localizedText) {
		this.localizedText = localizedText;
	}

	public LocalizationReviewStatus getReviewStatus() {
		return reviewStatus;
	}

	public void setReviewStatus(LocalizationReviewStatus reviewStatus) {
		this.reviewStatus = reviewStatus;
	}

	public String getVoiceReadableText() {
		return voiceReadableText;
	}

	public void setVoiceReadableText(String voiceReadableText) {
		this.voiceReadableText = voiceReadableText;
	}

	public String getApprovedHelpText() {
		return approvedHelpText;
	}

	public void setApprovedHelpText(String approvedHelpText) {
		this.approvedHelpText = approvedHelpText;
	}

	public String getSimplifiedText() {
		return simplifiedText;
	}

	public void setSimplifiedText(String simplifiedText) {
		this.simplifiedText = simplifiedText;
	}

	public String getTranslationProvenance() {
		return translationProvenance;
	}

	public void setTranslationProvenance(String translationProvenance) {
		this.translationProvenance = translationProvenance;
	}

	public String getTranslatedBy() {
		return translatedBy;
	}

	public void setTranslatedBy(String translatedBy) {
		this.translatedBy = translatedBy;
	}

	public String getReviewedBy() {
		return reviewedBy;
	}

	public void setReviewedBy(String reviewedBy) {
		this.reviewedBy = reviewedBy;
	}

	public Instant getReviewedAt() {
		return reviewedAt;
	}

	public void setReviewedAt(Instant reviewedAt) {
		this.reviewedAt = reviewedAt;
	}

	public String getClinicalApprovalReference() {
		return clinicalApprovalReference;
	}

	public void setClinicalApprovalReference(String clinicalApprovalReference) {
		this.clinicalApprovalReference = clinicalApprovalReference;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public String getExampleText() {
		return exampleText;
	}

	public void setExampleText(String exampleText) {
		this.exampleText = exampleText;
	}
}
