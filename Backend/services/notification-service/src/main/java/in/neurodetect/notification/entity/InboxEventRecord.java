package in.neurodetect.notification.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inbox_events")
public class InboxEventRecord {

	@Id
	private UUID id;

	@Column(name = "external_event_id", nullable = false, length = 128)
	private String externalEventId;

	@Column(name = "producer_service", nullable = false, length = 64)
	private String producerService;

	@Column(name = "event_type", nullable = false, length = 128)
	private String eventType;

	@Column(name = "event_version", nullable = false)
	private int eventVersion;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	@Column(name = "processing_status", nullable = false, length = 32)
	private String processingStatus;

	@Column(name = "processed_at")
	private Instant processedAt;

	@Column(name = "failure_reason", length = 500)
	private String failureReason;

	protected InboxEventRecord() {}

	public InboxEventRecord(
			UUID id,
			String externalEventId,
			String producerService,
			String eventType,
			int eventVersion,
			Instant receivedAt) {
		this.id = id;
		this.externalEventId = externalEventId;
		this.producerService = producerService;
		this.eventType = eventType;
		this.eventVersion = eventVersion;
		this.receivedAt = receivedAt;
		this.processingStatus = "RECEIVED";
	}

	public UUID getId() { return id; }
	public String getExternalEventId() { return externalEventId; }
	public String getProducerService() { return producerService; }
	public String getProcessingStatus() { return processingStatus; }

	public void markProcessed(Instant now) {
		this.processingStatus = "PROCESSED";
		this.processedAt = now;
	}

	public void markFailed(String reason, Instant now) {
		this.processingStatus = "FAILED";
		this.failureReason = reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason;
		this.processedAt = now;
	}
}
