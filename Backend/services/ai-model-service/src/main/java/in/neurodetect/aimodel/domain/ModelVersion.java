package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "model_versions")
public class ModelVersion {

	@Id
	private UUID id;

	@Column(name = "model_tag", nullable = false, unique = true, length = 120)
	private String modelTag;

	@Column(name = "base_model", nullable = false, length = 120)
	private String baseModel;

	@Column(nullable = false, length = 20)
	private String role; // LIVE, SHADOW, CANDIDATE, ARCHIVED

	@Column(nullable = false, length = 30)
	private String status; // TRAINING, BENCHMARKED, READY, FAILED

	@Column(name = "accuracy_score")
	private Double accuracyScore;

	@Column(name = "asd_adhd_f1")
	private Double asdAdhdF1;

	@Column(name = "hindi_parity_score")
	private Double hindiParityScore;

	@Column(name = "safety_gate_passed", nullable = false)
	private boolean safetyGatePassed;

	@Column(name = "training_samples_count", nullable = false)
	private int trainingSamplesCount;

	@Column(columnDefinition = "text")
	private String notes;

	@Column(name = "created_by", nullable = false, length = 120)
	private String createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "promoted_at")
	private Instant promotedAt;

	protected ModelVersion() {}

	public ModelVersion(String modelTag, String baseModel, String role, String status, int trainingSamplesCount, String notes, String createdBy) {
		this.id = UUID.randomUUID();
		this.modelTag = modelTag;
		this.baseModel = baseModel;
		this.role = role;
		this.status = status;
		this.trainingSamplesCount = trainingSamplesCount;
		this.notes = notes;
		this.createdBy = createdBy;
		this.createdAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) id = UUID.randomUUID();
		if (createdAt == null) createdAt = Instant.now();
	}

	public UUID getId() { return id; }
	public String getModelTag() { return modelTag; }
	public String getBaseModel() { return baseModel; }
	public String getRole() { return role; }
	public void setRole(String role) { this.role = role; }
	public String getStatus() { return status; }
	public void setStatus(String status) { this.status = status; }
	public Double getAccuracyScore() { return accuracyScore; }
	public void setAccuracyScore(Double accuracyScore) { this.accuracyScore = accuracyScore; }
	public Double getAsdAdhdF1() { return asdAdhdF1; }
	public void setAsdAdhdF1(Double asdAdhdF1) { this.asdAdhdF1 = asdAdhdF1; }
	public Double getHindiParityScore() { return hindiParityScore; }
	public void setHindiParityScore(Double hindiParityScore) { this.hindiParityScore = hindiParityScore; }
	public boolean isSafetyGatePassed() { return safetyGatePassed; }
	public void setSafetyGatePassed(boolean safetyGatePassed) { this.safetyGatePassed = safetyGatePassed; }
	public int getTrainingSamplesCount() { return trainingSamplesCount; }
	public void setTrainingSamplesCount(int trainingSamplesCount) { this.trainingSamplesCount = trainingSamplesCount; }
	public String getNotes() { return notes; }
	public void setNotes(String notes) { this.notes = notes; }
	public String getCreatedBy() { return createdBy; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getPromotedAt() { return promotedAt; }
	public void setPromotedAt(Instant promotedAt) { this.promotedAt = promotedAt; }
}
