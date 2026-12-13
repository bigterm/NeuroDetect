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
@Table(name = "review_decisions")
public class ReviewDecisionRecord implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "review_id", nullable = false)
	private UUID reviewId;

	@Column(name = "decision", nullable = false, length = 64)
	private String decision;

	@Column(name = "reason", columnDefinition = "text")
	private String reason;

	@Column(name = "actor_reference", nullable = false, length = 128)
	private String actorReference;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Transient
	private boolean isNewEntity = false;

	protected ReviewDecisionRecord() {
	}

	public ReviewDecisionRecord(
			UUID id,
			UUID reviewId,
			String decision,
			String reason,
			String actorReference,
			Instant createdAt) {
		this.id = id;
		this.reviewId = reviewId;
		this.decision = decision;
		this.reason = reason;
		this.actorReference = actorReference;
		this.createdAt = createdAt;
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

	public String getDecision() {
		return decision;
	}

	public String getReason() {
		return reason;
	}

	public String getActorReference() {
		return actorReference;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
