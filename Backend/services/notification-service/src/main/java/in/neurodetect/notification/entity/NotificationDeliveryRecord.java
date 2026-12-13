package in.neurodetect.notification.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_deliveries")
public class NotificationDeliveryRecord {

	@Id
	private UUID id;

	@Column(name = "notification_id", nullable = false)
	private UUID notificationId;

	@Column(name = "channel", nullable = false, length = 32)
	private String channel;

	@Column(name = "delivery_status", nullable = false, length = 32)
	private String deliveryStatus;

	@Column(name = "attempt_count", nullable = false)
	private int attemptCount;

	@Column(name = "last_attempt_at")
	private Instant lastAttemptAt;

	@Column(name = "delivered_at")
	private Instant deliveredAt;

	@Column(name = "failure_code", length = 64)
	private String failureCode;

	@Column(name = "next_retry_at")
	private Instant nextRetryAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected NotificationDeliveryRecord() {}

	public NotificationDeliveryRecord(UUID id, UUID notificationId, String channel, String deliveryStatus, Instant now) {
		this.id = id;
		this.notificationId = notificationId;
		this.channel = channel;
		this.deliveryStatus = deliveryStatus;
		this.attemptCount = 1;
		this.lastAttemptAt = now;
		this.deliveredAt = "DELIVERED".equals(deliveryStatus) ? now : null;
		this.createdAt = now;
	}

	public UUID getId() { return id; }
	public UUID getNotificationId() { return notificationId; }
	public String getChannel() { return channel; }
	public String getDeliveryStatus() { return deliveryStatus; }
	public int getAttemptCount() { return attemptCount; }
}
