package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "doctor_feedback_cases")
public class DoctorFeedbackCase {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "case_id", nullable = false)
	private UUID caseId;

	@Column(name = "child_age_months")
	private Integer childAgeMonths;

	@Column(nullable = false, length = 12)
	private String language = "en";

	@Column(name = "ai_model_tag", nullable = false, length = 120)
	private String aiModelTag;

	@Column(name = "ai_predicted_category", nullable = false, length = 30)
	private String aiPredictedCategory;

	@Column(name = "ai_confidence")
	private Double aiConfidence;

	@Column(name = "doctor_verdict", nullable = false, length = 20)
	private String doctorVerdict; // CORRECT, OVERRIDE

	@Column(name = "doctor_verified_category", nullable = false, length = 30)
	private String doctorVerifiedCategory;

	@Column(name = "doctor_notes_scrubbed", columnDefinition = "text")
	private String doctorNotesScrubbed;

	@Column(name = "top_triggers_json", columnDefinition = "text")
	private String topTriggersJson;

	@Column(name = "red_flags_json", columnDefinition = "text")
	private String redFlagsJson;

	@Column(name = "before_pdf_ref", length = 300)
	private String beforePdfRef;

	@Column(name = "after_pdf_ref", length = 300)
	private String afterPdfRef;

	@Column(name = "training_consent_granted", nullable = false)
	private boolean trainingConsentGranted;

	@Column(name = "pii_scrubbed", nullable = false)
	private boolean piiScrubbed = true;

	@Column(name = "included_in_dataset_id")
	private UUID includedInDatasetId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected DoctorFeedbackCase() {}

	public DoctorFeedbackCase(
			UUID assessmentId,
			UUID caseId,
			Integer childAgeMonths,
			String language,
			String aiModelTag,
			String aiPredictedCategory,
			Double aiConfidence,
			String doctorVerdict,
			String doctorVerifiedCategory,
			String doctorNotesScrubbed,
			String topTriggersJson,
			String redFlagsJson,
			String beforePdfRef,
			String afterPdfRef,
			boolean trainingConsentGranted) {
		this.id = UUID.randomUUID();
		this.assessmentId = assessmentId;
		this.caseId = caseId;
		this.childAgeMonths = childAgeMonths;
		this.language = language != null ? language : "en";
		this.aiModelTag = aiModelTag;
		this.aiPredictedCategory = aiPredictedCategory;
		this.aiConfidence = aiConfidence;
		this.doctorVerdict = doctorVerdict;
		this.doctorVerifiedCategory = doctorVerifiedCategory;
		this.doctorNotesScrubbed = doctorNotesScrubbed;
		this.topTriggersJson = topTriggersJson;
		this.redFlagsJson = redFlagsJson;
		this.beforePdfRef = beforePdfRef;
		this.afterPdfRef = afterPdfRef;
		this.trainingConsentGranted = trainingConsentGranted;
		this.piiScrubbed = true;
		this.createdAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) id = UUID.randomUUID();
		if (createdAt == null) createdAt = Instant.now();
	}

	public UUID getId() { return id; }
	public UUID getAssessmentId() { return assessmentId; }
	public UUID getCaseId() { return caseId; }
	public Integer getChildAgeMonths() { return childAgeMonths; }
	public String getLanguage() { return language; }
	public String getAiModelTag() { return aiModelTag; }
	public String getAiPredictedCategory() { return aiPredictedCategory; }
	public Double getAiConfidence() { return aiConfidence; }
	public String getDoctorVerdict() { return doctorVerdict; }
	public String getDoctorVerifiedCategory() { return doctorVerifiedCategory; }
	public String getDoctorNotesScrubbed() { return doctorNotesScrubbed; }
	public String getTopTriggersJson() { return topTriggersJson; }
	public String getRedFlagsJson() { return redFlagsJson; }
	public String getBeforePdfRef() { return beforePdfRef; }
	public String getAfterPdfRef() { return afterPdfRef; }
	public boolean isTrainingConsentGranted() { return trainingConsentGranted; }
	public boolean isPiiScrubbed() { return piiScrubbed; }
	public UUID getIncludedInDatasetId() { return includedInDatasetId; }
	public void setIncludedInDatasetId(UUID includedInDatasetId) { this.includedInDatasetId = includedInDatasetId; }
	public Instant getCreatedAt() { return createdAt; }
}
