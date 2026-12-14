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

	@Column(name = "question_type", length = 50)
	private String questionType = "SINGLE_CHOICE";

	@Column(name = "allowed_responses", columnDefinition = "text")
	private String allowedResponses;

	@Column(name = "branching_rules", columnDefinition = "text")
	private String branchingRules;

	@Column(name = "scoring_rules", columnDefinition = "text")
	private String scoringRules;

	@Column(name = "required", nullable = false)
	private boolean required = true;

	@Column(name = "status", length = 30)
	private String status = "PUBLISHED";

	@Column(name = "source_page", length = 50)
	private String sourcePage;

	@Column(name = "canonical_alias", length = 64)
	private String canonicalAlias;

	@Column(name = "min_age_months", nullable = false)
	private int minAgeMonths = 18;

	@Column(name = "max_age_months", nullable = false)
	private int maxAgeMonths = 216;

	@Column(name = "is_differential", nullable = false)
	private boolean differential = false;

	@Column(name = "is_red_flag", nullable = false)
	private boolean redFlag = false;

	@Column(name = "is_medical_rule_out", nullable = false)
	private boolean medicalRuleOut = false;

	@Column(name = "setting_context", nullable = false, length = 30)
	private String settingContext = "GENERAL";

	@Column(name = "information_weight", nullable = false)
	private double informationWeight = 1.0;

	@Column(name = "duplicate_of_canonical_id", length = 64)
	private String duplicateOfCanonicalId;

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

	public void setClinicalReviewStatus(ClinicalReviewStatus clinicalReviewStatus) {
		this.clinicalReviewStatus = clinicalReviewStatus;
	}

	public String getQuestionType() {
		return questionType;
	}

	public void setQuestionType(String questionType) {
		this.questionType = questionType;
	}

	public String getAllowedResponses() {
		return allowedResponses;
	}

	public void setAllowedResponses(String allowedResponses) {
		this.allowedResponses = allowedResponses;
	}

	public String getBranchingRules() {
		return branchingRules;
	}

	public void setBranchingRules(String branchingRules) {
		this.branchingRules = branchingRules;
	}

	public String getScoringRules() {
		return scoringRules;
	}

	public void setScoringRules(String scoringRules) {
		this.scoringRules = scoringRules;
	}

	public boolean isRequired() {
		return required;
	}

	public void setRequired(boolean required) {
		this.required = required;
	}

	public String getStatus() {
		return status != null ? status : "PUBLISHED";
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public String getSourcePage() {
		return sourcePage;
	}

	public void setSourcePage(String sourcePage) {
		this.sourcePage = sourcePage;
	}

	public String getCanonicalAlias() {
		return canonicalAlias;
	}

	public void setCanonicalAlias(String canonicalAlias) {
		this.canonicalAlias = canonicalAlias;
	}

	public void setOriginalText(String originalText) {
		this.originalText = originalText;
	}

	public void setPrimaryDomain(String primaryDomain) {
		this.primaryDomain = primaryDomain;
	}

	public void setCanonicalQuestionId(String canonicalQuestionId) {
		this.canonicalQuestionId = canonicalQuestionId;
	}

	public void approve() {
		this.clinicalReviewStatus = ClinicalReviewStatus.APPROVED;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public int getMinAgeMonths() {
		return minAgeMonths;
	}

	public void setMinAgeMonths(int minAgeMonths) {
		this.minAgeMonths = minAgeMonths;
	}

	public int getMaxAgeMonths() {
		return maxAgeMonths;
	}

	public void setMaxAgeMonths(int maxAgeMonths) {
		this.maxAgeMonths = maxAgeMonths;
	}

	public boolean isDifferential() {
		return differential;
	}

	public void setDifferential(boolean differential) {
		this.differential = differential;
	}

	public boolean isRedFlag() {
		return redFlag;
	}

	public void setRedFlag(boolean redFlag) {
		this.redFlag = redFlag;
	}

	public boolean isMedicalRuleOut() {
		return medicalRuleOut;
	}

	public void setMedicalRuleOut(boolean medicalRuleOut) {
		this.medicalRuleOut = medicalRuleOut;
	}

	public String getSettingContext() {
		return settingContext != null ? settingContext : "GENERAL";
	}

	public void setSettingContext(String settingContext) {
		this.settingContext = settingContext != null ? settingContext : "GENERAL";
	}

	public double getInformationWeight() {
		return informationWeight;
	}

	public void setInformationWeight(double informationWeight) {
		this.informationWeight = informationWeight;
	}

	public String getDuplicateOfCanonicalId() {
		return duplicateOfCanonicalId;
	}

	public void setDuplicateOfCanonicalId(String duplicateOfCanonicalId) {
		this.duplicateOfCanonicalId = duplicateOfCanonicalId;
	}
}
