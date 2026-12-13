package in.neurodetect.report.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "reports")
public class ReportRecord implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "report_reference", nullable = false, unique = true, length = 64)
	private String reportReference;

	@Column(name = "case_id", nullable = false)
	private UUID caseId;

	@Column(name = "case_reference", nullable = false, length = 64)
	private String caseReference;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "submission_reference", nullable = false, length = 128)
	private String submissionReference;

	@Enumerated(EnumType.STRING)
	@Column(name = "report_type", nullable = false, length = 64)
	private ReportType reportType;

	@Column(name = "report_version", nullable = false)
	private int reportVersion;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 32)
	private ReportStatus status;

	@Column(name = "storage_reference", length = 512)
	private String storageReference;

	@Column(name = "file_checksum", length = 64)
	private String fileChecksum;

	@Column(name = "file_size_bytes")
	private Long fileSizeBytes;

	@Column(name = "generated_at")
	private Instant generatedAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "error_message", length = 1000)
	private String errorMessage;

	@jakarta.persistence.Transient
	private boolean isNewEntity = false;

	protected ReportRecord() {
	}

	public ReportRecord(
			UUID id,
			String reportReference,
			UUID caseId,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			ReportType reportType,
			int reportVersion,
			ReportStatus status,
			Instant createdAt,
			Instant updatedAt) {
		this.id = id;
		this.reportReference = reportReference;
		this.caseId = caseId;
		this.caseReference = caseReference;
		this.assessmentId = assessmentId;
		this.submissionReference = submissionReference;
		this.reportType = reportType;
		this.reportVersion = reportVersion;
		this.status = status;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		this.isNewEntity = true;
	}

	@Override
	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return isNewEntity;
	}

	public void markNotNew() {
		this.isNewEntity = false;
	}

	public String getReportReference() {
		return reportReference;
	}

	public UUID getCaseId() {
		return caseId;
	}

	public String getCaseReference() {
		return caseReference;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public String getSubmissionReference() {
		return submissionReference;
	}

	public ReportType getReportType() {
		return reportType;
	}

	public int getReportVersion() {
		return reportVersion;
	}

	public ReportStatus getStatus() {
		return status;
	}

	public void setStatus(ReportStatus status) {
		this.status = status;
	}

	public String getStorageReference() {
		return storageReference;
	}

	public void setStorageReference(String storageReference) {
		this.storageReference = storageReference;
	}

	public String getFileChecksum() {
		return fileChecksum;
	}

	public void setFileChecksum(String fileChecksum) {
		this.fileChecksum = fileChecksum;
	}

	public Long getFileSizeBytes() {
		return fileSizeBytes;
	}

	public void setFileSizeBytes(Long fileSizeBytes) {
		this.fileSizeBytes = fileSizeBytes;
	}

	public Instant getGeneratedAt() {
		return generatedAt;
	}

	public void setGeneratedAt(Instant generatedAt) {
		this.generatedAt = generatedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public void setErrorMessage(String errorMessage) {
		this.errorMessage = errorMessage;
	}
}
