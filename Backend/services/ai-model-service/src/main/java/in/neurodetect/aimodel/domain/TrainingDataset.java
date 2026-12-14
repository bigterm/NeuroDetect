package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "training_datasets")
public class TrainingDataset {

	@Id
	private UUID id;

	@Column(nullable = false, length = 200)
	private String name;

	@Column(name = "source_type", nullable = false, length = 40)
	private String sourceType;

	@Column(nullable = false, length = 30)
	private String format;

	@Column(name = "record_count", nullable = false)
	private int recordCount;

	@Column(name = "valid_record_count", nullable = false)
	private int validRecordCount;

	@Column(name = "pii_scrubbed", nullable = false)
	private boolean piiScrubbed;

	@Column(name = "consent_verified", nullable = false)
	private boolean consentVerified;

	@Column(name = "validation_status", nullable = false, length = 30)
	private String validationStatus;

	@Column(nullable = false, length = 64)
	private String sha256;

	@Column(name = "storage_path", nullable = false, length = 500)
	private String storagePath;

	@Column(name = "metadata_json", columnDefinition = "text")
	private String metadataJson;

	@Column(name = "uploaded_by", nullable = false, length = 120)
	private String uploadedBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected TrainingDataset() {}

	public TrainingDataset(
			String name,
			String sourceType,
			String format,
			int recordCount,
			int validRecordCount,
			boolean piiScrubbed,
			boolean consentVerified,
			String validationStatus,
			String sha256,
			String storagePath,
			String metadataJson,
			String uploadedBy) {
		this.id = UUID.randomUUID();
		this.name = name;
		this.sourceType = sourceType;
		this.format = format;
		this.recordCount = recordCount;
		this.validRecordCount = validRecordCount;
		this.piiScrubbed = piiScrubbed;
		this.consentVerified = consentVerified;
		this.validationStatus = validationStatus;
		this.sha256 = sha256;
		this.storagePath = storagePath;
		this.metadataJson = metadataJson;
		this.uploadedBy = uploadedBy;
		this.createdAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) id = UUID.randomUUID();
		if (createdAt == null) createdAt = Instant.now();
	}

	public UUID getId() { return id; }
	public String getName() { return name; }
	public String getSourceType() { return sourceType; }
	public String getFormat() { return format; }
	public int getRecordCount() { return recordCount; }
	public int getValidRecordCount() { return validRecordCount; }
	public boolean isPiiScrubbed() { return piiScrubbed; }
	public boolean isConsentVerified() { return consentVerified; }
	public String getValidationStatus() { return validationStatus; }
	public String getSha256() { return sha256; }
	public String getStoragePath() { return storagePath; }
	public String getMetadataJson() { return metadataJson; }
	public String getUploadedBy() { return uploadedBy; }
	public Instant getCreatedAt() { return createdAt; }
}
