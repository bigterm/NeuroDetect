package in.neurodetect.review.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "review_audit_events")
public class ReviewAuditEventRecord implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "review_id", nullable = false)
	private UUID reviewId;

	@Column(name = "actor_reference", nullable = false, length = 128)
	private String actorReference;

	@Column(name = "action", nullable = false, length = 64)
	private String action;

	@Column(name = "timestamp", nullable = false)
	private Instant timestamp;

	@Column(name = "metadata_json", columnDefinition = "text")
	private String metadataJson;

	@Transient
	private boolean isNewEntity = false;

	protected ReviewAuditEventRecord() {
	}

	public ReviewAuditEventRecord(
			UUID id,
			UUID reviewId,
			String actorReference,
			String action,
			Instant timestamp,
			String metadataJson) {
		this.id = id;
		this.reviewId = reviewId;
		this.actorReference = actorReference;
		this.action = action;
		this.timestamp = timestamp;
		this.metadataJson = metadataJson;
		this.isNewEntity = true;
	}

	@Override
	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return isNewEntity;
	}

	public UUID getReviewId() {
		return reviewId;
	}

	public String getActorReference() {
		return actorReference;
	}

	public String getAction() {
		return action;
	}

	public Instant getTimestamp() {
		return timestamp;
	}

	public String getMetadataJson() {
		return metadataJson;
	}
}
