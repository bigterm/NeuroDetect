package in.neurodetect.notification.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreferenceRecord {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false, length = 128)
	private String userId;

	@Column(name = "notification_type", nullable = false, length = 64)
	private String notificationType;

	@Column(name = "channel", nullable = false, length = 32)
	private String channel;

	@Column(name = "enabled", nullable = false)
	private boolean enabled;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected NotificationPreferenceRecord() {}

	public NotificationPreferenceRecord(UUID id, String userId, String notificationType, String channel, boolean enabled, Instant updatedAt) {
		this.id = id;
		this.userId = userId;
		this.notificationType = notificationType;
		this.channel = channel;
		this.enabled = enabled;
		this.updatedAt = updatedAt;
	}

	public UUID getId() { return id; }
	public String getUserId() { return userId; }
	public String getNotificationType() { return notificationType; }
	public String getChannel() { return channel; }
	public boolean isEnabled() { return enabled; }
	public Instant getUpdatedAt() { return updatedAt; }

	public void updateEnabled(boolean enabled, Instant now) {
		this.enabled = enabled;
		this.updatedAt = now;
	}
}
