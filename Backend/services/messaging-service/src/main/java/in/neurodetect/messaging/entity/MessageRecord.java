package in.neurodetect.messaging.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "messages")
public class MessageRecord {

	@Id
	private UUID id;

	@Column(name = "thread_id", nullable = false)
	private UUID threadId;

	@Column(name = "sender_user_id", nullable = false, length = 128)
	private String senderUserId;

	@Column(name = "sender_role", nullable = false, length = 32)
	private String senderRole;

	@Column(name = "message_type", nullable = false, length = 32)
	private String messageType;

	@Column(name = "body", nullable = false, length = 2000)
	private String body;

	@Column(name = "client_message_id", nullable = false, length = 128)
	private String clientMessageId;

	@Column(name = "status", nullable = false, length = 32)
	private String status;

	@Column(name = "reply_to_message_id")
	private UUID replyToMessageId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "edited_at")
	private Instant editedAt;

	@Version
	private long version;

	protected MessageRecord() {}

	public MessageRecord(
			UUID id,
			UUID threadId,
			String senderUserId,
			String senderRole,
			String messageType,
			String body,
			String clientMessageId,
			UUID replyToMessageId,
			Instant createdAt) {
		this.id = id;
		this.threadId = threadId;
		this.senderUserId = senderUserId;
		this.senderRole = senderRole;
		this.messageType = messageType;
		this.body = body;
		this.clientMessageId = clientMessageId;
		this.status = "SENT";
		this.replyToMessageId = replyToMessageId;
		this.createdAt = createdAt;
	}

	public UUID getId() { return id; }
	public UUID getThreadId() { return threadId; }
	public String getSenderUserId() { return senderUserId; }
	public String getSenderRole() { return senderRole; }
	public String getMessageType() { return messageType; }
	public String getBody() { return body; }
	public String getClientMessageId() { return clientMessageId; }
	public String getStatus() { return status; }
	public UUID getReplyToMessageId() { return replyToMessageId; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getEditedAt() { return editedAt; }
}
