package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "training_jobs")
public class TrainingJob {

	@Id
	private UUID id;

	@Column(name = "candidate_model_tag", nullable = false, length = 120)
	private String candidateModelTag;

	@Column(name = "base_model_tag", nullable = false, length = 120)
	private String baseModelTag;

	@Column(name = "live_model_tag_during_run", nullable = false, length = 120)
	private String liveModelTagDuringRun;

	@Column(name = "training_mode", nullable = false, length = 30)
	private String trainingMode; // SFT, DPO, SFT_PLUS_DPO

	@Column(name = "dataset_ids_json", nullable = false, columnDefinition = "text")
	private String datasetIdsJson;

	@Column(nullable = false, length = 30)
	private String status; // QUEUED, RUNNING, BENCHMARKING, COMPLETED, FAILED

	@Column(name = "progress_percent", nullable = false)
	private int progressPercent;

	@Column(name = "metrics_json", columnDefinition = "text")
	private String metricsJson;

	@Column(name = "safety_report_json", columnDefinition = "text")
	private String safetyReportJson;

	@Column(name = "error_message", columnDefinition = "text")
	private String errorMessage;

	@Column(name = "started_by", nullable = false, length = 120)
	private String startedBy;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	protected TrainingJob() {}

	public TrainingJob(
			String candidateModelTag,
			String baseModelTag,
			String liveModelTagDuringRun,
			String trainingMode,
			String datasetIdsJson,
			String startedBy) {
		this.id = UUID.randomUUID();
		this.candidateModelTag = candidateModelTag;
		this.baseModelTag = baseModelTag;
		this.liveModelTagDuringRun = liveModelTagDuringRun;
		this.trainingMode = trainingMode;
		this.datasetIdsJson = datasetIdsJson;
		this.status = "QUEUED";
		this.progressPercent = 0;
		this.startedBy = startedBy;
		this.startedAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) id = UUID.randomUUID();
		if (startedAt == null) startedAt = Instant.now();
	}

	public UUID getId() { return id; }
	public String getCandidateModelTag() { return candidateModelTag; }
	public String getBaseModelTag() { return baseModelTag; }
	public String getLiveModelTagDuringRun() { return liveModelTagDuringRun; }
	public String getTrainingMode() { return trainingMode; }
	public String getDatasetIdsJson() { return datasetIdsJson; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public int getProgressPercent() { return progressPercent; }
	public void setProgressPercent(int progressPercent) { this.progressPercent = progressPercent; }
	public String getMetricsJson() { return metricsJson; }
	public void setMetricsJson(String metricsJson) { this.metricsJson = metricsJson; }
	public String getSafetyReportJson() { return safetyReportJson; }
	public void setSafetyReportJson(String safetyReportJson) { this.safetyReportJson = safetyReportJson; }
	public String getErrorMessage() { return errorMessage; }
	public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
	public String getStartedBy() { return startedBy; }
	public Instant getStartedAt() { return startedAt; }
	public Instant getCompletedAt() { return completedAt; }
	public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
