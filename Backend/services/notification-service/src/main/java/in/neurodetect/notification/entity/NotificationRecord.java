package in.neurodetect.notification.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "notifications")
public class NotificationRecord {

	@Id
	private UUID id;

	@Column(name = "recipient_user_id", nullable = false, length = 128)
	private String recipientUserId;

	@Column(name = "notification_type", nullable = false, length = 64)
	private String notificationType;

	@Column(name = "title", nullable = false, length = 180)
	private String title;

	@Column(name = "body", nullable = false, length = 500)
	private String body;

	@Column(name = "source_service", nullable = false, length = 64)
	private String sourceService;

	@Column(name = "source_event_id", nullable = false, length = 128)
	private String sourceEventId;

	@Column(name = "related_resource_type", length = 64)
	private String relatedResourceType;

	@Column(name = "related_resource_id", length = 128)
	private String relatedResourceId;

	@Column(name = "action_path", length = 255)
	private String actionPath;

	@Column(name = "priority", nullable = false, length = 32)
	private String priority;

	@Column(name = "read_at")
	private Instant readAt;

	@Column(name = "archived_at")
	private Instant archivedAt;

	@Column(name = "expires_at")
	private Instant expiresAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Version
	private long version;

	protected NotificationRecord() {}

	public NotificationRecord(
			UUID id,
			String recipientUserId,
			String notificationType,
			String title,
			String body,
			String sourceService,
			String sourceEventId,
			String relatedResourceType,
			String relatedResourceId,
			String actionPath,
			String priority,
			Instant createdAt) {
		this.id = id;
		this.recipientUserId = recipientUserId;
		this.notificationType = notificationType;
		this.title = title;
		this.body = body;
		this.sourceService = sourceService;
		this.sourceEventId = sourceEventId;
		this.relatedResourceType = relatedResourceType;
		this.relatedResourceId = relatedResourceId;
		this.actionPath = actionPath;
		this.priority = priority;
		this.createdAt = createdAt;
	}

	public UUID getId() { return id; }
	public String getRecipientUserId() { return recipientUserId; }
	public String getNotificationType() { return notificationType; }
	public String getTitle() { return title; }
	public String getBody() { return body; }
	public String getSourceService() { return sourceService; }
	public String getSourceEventId() { return sourceEventId; }
	public String getRelatedResourceType() { return relatedResourceType; }
	public String getRelatedResourceId() { return relatedResourceId; }
	public String getActionPath() { return actionPath; }
	public String getPriority() { return priority; }
	public Instant getReadAt() { return readAt; }
	public Instant getArchivedAt() { return archivedAt; }
	public Instant getExpiresAt() { return expiresAt; }
	public Instant getCreatedAt() { return createdAt; }
	public long getVersion() { return version; }

	public void markRead(Instant at) {
		if (this.readAt == null) {
			this.readAt = at;
		}
	}

	public void archive(Instant at) {
		if (this.archivedAt == null) {
			this.archivedAt = at;
		}
		if (this.readAt == null) {
			this.readAt = at;
		}
	}
}
