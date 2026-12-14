package in.neurodetect.aimodel.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "model_audit_events")
public class ModelAuditEvent {

	@Id
	private UUID id;

	@Column(name = "event_type", nullable = false, length = 60)
	private String eventType;

	@Column(name = "actor_id", nullable = false, length = 120)
	private String actorId;

	@Column(name = "target_id", length = 120)
	private String targetId;

	@Column(columnDefinition = "text")
	private String details;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected ModelAuditEvent() {}

	public ModelAuditEvent(String eventType, String actorId, String targetId, String details) {
		this.id = UUID.randomUUID();
		this.eventType = eventType;
		this.actorId = actorId;
		this.targetId = targetId;
		this.details = details;
		this.createdAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) id = UUID.randomUUID();
		if (createdAt == null) createdAt = Instant.now();
	}

	public UUID getId() { return id; }
	public String getEventType() { return eventType; }
	public String getActorId() { return actorId; }
	public String getTargetId() { return targetId; }
	public String getDetails() { return details; }
	public Instant getCreatedAt() { return createdAt; }
}
