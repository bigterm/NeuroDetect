package in.neurodetect.messaging.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "outbox_events")
public class OutboxEventRecord {

	@Id
	private UUID id;

	@Column(name = "event_type", nullable = false, length = 128)
	private String eventType;

	@Column(name = "aggregate_id", nullable = false, length = 128)
	private String aggregateId;

	@Column(name = "payload_json", nullable = false, columnDefinition = "TEXT")
	private String payloadJson;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "published_at")
	private Instant publishedAt;

	@Column(name = "attempt_count", nullable = false)
	private int attemptCount;

	@Column(name = "next_retry_at")
	private Instant nextRetryAt;

	@Column(name = "last_error", length = 500)
	private String lastError;

	protected OutboxEventRecord() {}

	public OutboxEventRecord(UUID id, String eventType, String aggregateId, String payloadJson, Instant createdAt) {
		this.id = id;
		this.eventType = eventType;
		this.aggregateId = aggregateId;
		this.payloadJson = payloadJson;
		this.createdAt = createdAt;
		this.attemptCount = 0;
		this.nextRetryAt = createdAt;
	}

	public UUID getId() { return id; }
	public String getEventType() { return eventType; }
	public String getAggregateId() { return aggregateId; }
	public String getPayloadJson() { return payloadJson; }
	public int getAttemptCount() { return attemptCount; }

	public void markPublished(Instant now) {
		this.publishedAt = now;
		this.lastError = null;
	}

	public void markFailedAttempt(String error, Instant now) {
		this.attemptCount++;
		this.lastError = error != null && error.length() > 500 ? error.substring(0, 500) : error;
		long backoffSeconds = Math.min(300, (long) Math.pow(2, Math.min(8, this.attemptCount)) * 5L);
		this.nextRetryAt = now.plusSeconds(backoffSeconds);
	}
}
