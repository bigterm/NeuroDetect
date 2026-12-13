package in.neurodetect.messaging.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "thread_participants")
public class ThreadParticipantRecord {

	@Id
	private UUID id;

	@Column(name = "thread_id", nullable = false)
	private UUID threadId;

	@Column(name = "user_id", nullable = false, length = 128)
	private String userId;

	@Column(name = "participant_role", nullable = false, length = 32)
	private String participantRole;

	@Column(name = "display_name", length = 160)
	private String displayName;

	@Column(name = "joined_at", nullable = false)
	private Instant joinedAt;

	@Column(name = "access_revoked_at")
	private Instant accessRevokedAt;

	@Column(name = "last_read_message_id")
	private UUID lastReadMessageId;

	@Column(name = "last_read_at")
	private Instant lastReadAt;

	protected ThreadParticipantRecord() {}

	public ThreadParticipantRecord(
			UUID id,
			UUID threadId,
			String userId,
			String participantRole,
			String displayName,
			Instant joinedAt) {
		this.id = id;
		this.threadId = threadId;
		this.userId = userId;
		this.participantRole = participantRole;
		this.displayName = displayName;
		this.joinedAt = joinedAt;
	}

	public UUID getId() { return id; }
	public UUID getThreadId() { return threadId; }
	public String getUserId() { return userId; }
	public String getParticipantRole() { return participantRole; }
	public String getDisplayName() { return displayName; }
	public Instant getJoinedAt() { return joinedAt; }
	public Instant getAccessRevokedAt() { return accessRevokedAt; }
	public UUID getLastReadMessageId() { return lastReadMessageId; }
	public Instant getLastReadAt() { return lastReadAt; }

	public boolean isActive() {
		return this.accessRevokedAt == null;
	}

	public void revokeAccess(Instant now) {
		this.accessRevokedAt = now;
	}

	public void markRead(UUID messageId, Instant at) {
		this.lastReadMessageId = messageId;
		this.lastReadAt = at;
	}
}
