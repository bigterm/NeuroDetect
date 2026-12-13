package in.neurodetect.messaging.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "message_audit")
public class MessageAuditRecord {

	@Id
	private UUID id;

	@Column(name = "thread_id", nullable = false)
	private UUID threadId;

	@Column(name = "message_id")
	private UUID messageId;

	@Column(name = "action", nullable = false, length = 64)
	private String action;

	@Column(name = "actor_user_id", nullable = false, length = 128)
	private String actorUserId;

	@Column(name = "timestamp", nullable = false)
	private Instant timestamp;

	@Column(name = "correlation_id", length = 128)
	private String correlationId;

	@Column(name = "event_metadata", length = 500)
	private String eventMetadata;

	protected MessageAuditRecord() {}

	public MessageAuditRecord(
			UUID id,
			UUID threadId,
			UUID messageId,
			String action,
			String actorUserId,
			Instant timestamp,
			String correlationId,
			String eventMetadata) {
		this.id = id;
		this.threadId = threadId;
		this.messageId = messageId;
		this.action = action;
		this.actorUserId = actorUserId;
		this.timestamp = timestamp;
		this.correlationId = correlationId;
		this.eventMetadata = eventMetadata;
	}
}
