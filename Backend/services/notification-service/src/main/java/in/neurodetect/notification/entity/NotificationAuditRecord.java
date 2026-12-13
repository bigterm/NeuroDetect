package in.neurodetect.notification.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_audit")
public class NotificationAuditRecord {

	@Id
	private UUID id;

	@Column(name = "notification_id")
	private UUID notificationId;

	@Column(name = "action", nullable = false, length = 64)
	private String action;

	@Column(name = "actor_user_id", nullable = false, length = 128)
	private String actorUserId;

	@Column(name = "event_time", nullable = false)
	private Instant eventTime;

	@Column(name = "metadata", length = 500)
	private String metadata;

	protected NotificationAuditRecord() {}

	public NotificationAuditRecord(UUID id, UUID notificationId, String action, String actorUserId, Instant eventTime, String metadata) {
		this.id = id;
		this.notificationId = notificationId;
		this.action = action;
		this.actorUserId = actorUserId;
		this.eventTime = eventTime;
		this.metadata = metadata;
	}
}
