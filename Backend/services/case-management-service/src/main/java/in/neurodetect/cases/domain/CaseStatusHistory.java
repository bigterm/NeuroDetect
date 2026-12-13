package in.neurodetect.cases.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "case_status_history")
public class CaseStatusHistory {

	@Id
	private UUID id;

	@Column(name = "case_id", nullable = false)
	private UUID caseId;

	@Enumerated(EnumType.STRING)
	@Column(name = "previous_status", length = 40)
	private CaseStatus previousStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "new_status", nullable = false, length = 40)
	private CaseStatus newStatus;

	@Column(name = "actor_reference", nullable = false, length = 128)
	private String actorReference;

	@Column(columnDefinition = "TEXT")
	private String reason;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected CaseStatusHistory() {}

	public CaseStatusHistory(
			UUID id,
			UUID caseId,
			CaseStatus previousStatus,
			CaseStatus newStatus,
			String actorReference,
			String reason,
			Instant createdAt) {
		this.id = Objects.requireNonNull(id, "id");
		this.caseId = Objects.requireNonNull(caseId, "caseId");
		this.previousStatus = previousStatus;
		this.newStatus = Objects.requireNonNull(newStatus, "newStatus");
		this.actorReference = Objects.requireNonNull(actorReference, "actorReference");
		this.reason = reason;
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public UUID getId() { return id; }
	public UUID getCaseId() { return caseId; }
	public CaseStatus getPreviousStatus() { return previousStatus; }
	public CaseStatus getNewStatus() { return newStatus; }
	public String getActorReference() { return actorReference; }
	public String getReason() { return reason; }
	public Instant getCreatedAt() { return createdAt; }
}
