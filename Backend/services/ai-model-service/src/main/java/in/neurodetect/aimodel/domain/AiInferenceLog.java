package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ai_inference_logs")
public class AiInferenceLog {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "child_age_months")
	private Integer childAgeMonths;

	@Column(name = "language", nullable = false, length = 16)
	private String language;

	@Column(name = "served_by_model_tag", nullable = false, length = 120)
	private String servedByModelTag;

	@Column(name = "used_ollama", nullable = false)
	private boolean usedOllama;

	@Column(name = "latency_ms", nullable = false)
	private long latencyMs;

	@Column(name = "predicted_category", nullable = false, length = 40)
	private String predictedCategory;

	@Column(name = "confidence", nullable = false)
	private double confidence;

	@Column(name = "asd_rating", nullable = false)
	private double asdRating;

	@Column(name = "adhd_rating", nullable = false)
	private double adhdRating;

	@Column(name = "asd_adhd_rating", nullable = false)
	private double asdAdhdRating;

	@Column(name = "normal_rating", nullable = false)
	private double normalRating;

	@Column(name = "prompt_input", nullable = false, columnDefinition = "text")
	private String promptInput;

	@Column(name = "qwen_thinking", columnDefinition = "text")
	private String qwenThinking;

	@Column(name = "qwen_raw_output", columnDefinition = "text")
	private String qwenRawOutput;

	@Column(name = "rationale", columnDefinition = "text")
	private String rationale;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AiInferenceLog() {}

	public AiInferenceLog(
			UUID id,
			UUID assessmentId,
			Integer childAgeMonths,
			String language,
			String servedByModelTag,
			boolean usedOllama,
			long latencyMs,
			String predictedCategory,
			double confidence,
			double asdRating,
			double adhdRating,
			double asdAdhdRating,
			double normalRating,
			String promptInput,
			String qwenThinking,
			String qwenRawOutput,
			String rationale,
			Instant createdAt) {
		this.id = id;
		this.assessmentId = assessmentId;
		this.childAgeMonths = childAgeMonths;
		this.language = language;
		this.servedByModelTag = servedByModelTag;
		this.usedOllama = usedOllama;
		this.latencyMs = latencyMs;
		this.predictedCategory = predictedCategory;
		this.confidence = confidence;
		this.asdRating = asdRating;
		this.adhdRating = adhdRating;
		this.asdAdhdRating = asdAdhdRating;
		this.normalRating = normalRating;
		this.promptInput = promptInput;
		this.qwenThinking = qwenThinking;
		this.qwenRawOutput = qwenRawOutput;
		this.rationale = rationale;
		this.createdAt = createdAt;
	}

	public UUID getId() { return id; }
	public UUID getAssessmentId() { return assessmentId; }
	public Integer getChildAgeMonths() { return childAgeMonths; }
	public String getLanguage() { return language; }
	public String getServedByModelTag() { return servedByModelTag; }
	public boolean isUsedOllama() { return usedOllama; }
	public long getLatencyMs() { return latencyMs; }
	public String getPredictedCategory() { return predictedCategory; }
	public double getConfidence() { return confidence; }
	public double getAsdRating() { return asdRating; }
	public double getAdhdRating() { return adhdRating; }
	public double getAsdAdhdRating() { return asdAdhdRating; }
	public double getNormalRating() { return normalRating; }
	public String getPromptInput() { return promptInput; }
	public String getQwenThinking() { return qwenThinking; }
	public String getQwenRawOutput() { return qwenRawOutput; }
	public String getRationale() { return rationale; }
	public Instant getCreatedAt() { return createdAt; }
}
