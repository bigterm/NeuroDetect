package in.neurodetect.messaging.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "message_threads")
public class MessageThreadRecord {

	@Id
	private UUID id;

	@Column(name = "case_id", nullable = false)
	private UUID caseId;

	@Column(name = "child_id")
	private UUID childId;

	@Column(name = "case_reference", length = 64)
	private String caseReference;

	@Column(name = "thread_type", nullable = false, length = 48)
	private String threadType;

	@Column(name = "status", nullable = false, length = 32)
	private String status;

	@Column(name = "created_by_user_id", nullable = false, length = 128)
	private String createdByUserId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "last_message_at")
	private Instant lastMessageAt;

	@Column(name = "last_message_preview", length = 160)
	private String lastMessagePreview;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "closed_reason", length = 255)
	private String closedReason;

	@Version
	private long version;

	protected MessageThreadRecord() {}

	public MessageThreadRecord(
			UUID id,
			UUID caseId,
			UUID childId,
			String caseReference,
			String threadType,
			String createdByUserId,
			Instant now) {
		this.id = id;
		this.caseId = caseId;
		this.childId = childId;
		this.caseReference = caseReference;
		this.threadType = threadType;
		this.status = "ACTIVE";
		this.createdByUserId = createdByUserId;
		this.createdAt = now;
		this.updatedAt = now;
	}

	public UUID getId() { return id; }
	public UUID getCaseId() { return caseId; }
	public UUID getChildId() { return childId; }
	public String getCaseReference() { return caseReference; }
	public String getThreadType() { return threadType; }
	public String getStatus() { return status; }
	public String getCreatedByUserId() { return createdByUserId; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public Instant getLastMessageAt() { return lastMessageAt; }
	public String getLastMessagePreview() { return lastMessagePreview; }
	public Instant getClosedAt() { return closedAt; }
	public String getClosedReason() { return closedReason; }
	public long getVersion() { return version; }

	public boolean isWritable() {
		return "ACTIVE".equals(this.status);
	}

	public void recordLastMessage(Instant at, String body) {
		this.lastMessageAt = at;
		this.updatedAt = at;
		String clean = body == null ? "" : body.replaceAll("\\s+", " ").trim();
		this.lastMessagePreview = clean.length() > 140 ? clean.substring(0, 140) + "…" : clean;
	}

	public void close(String reason, Instant now) {
		this.status = "CLOSED";
		this.closedAt = now;
		this.closedReason = reason;
		this.updatedAt = now;
	}

	public void reopen(Instant now) {
		this.status = "ACTIVE";
		this.closedAt = null;
		this.closedReason = null;
		this.updatedAt = now;
	}
}
