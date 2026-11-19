package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "assessment_state_history")
public class AssessmentStateHistory {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "transition_sequence", nullable = false)
	private int transitionSequence;

	@Column(name = "from_status", length = 40)
	private String fromStatus;

	@Column(name = "to_status", nullable = false, length = 40)
	private String toStatus;

	@Column(name = "reason_code", nullable = false, length = 100)
	private String reasonCode;

	@Column(name = "changed_at", nullable = false)
	private Instant changedAt;

	protected AssessmentStateHistory() {
	}

	public static AssessmentStateHistory create(
			UUID assessmentId,
			int sequence,
			String fromStatus,
			String toStatus,
			String reasonCode,
			Instant changedAt) {
		AssessmentStateHistory history = new AssessmentStateHistory();
		history.id = UUID.randomUUID();
		history.assessmentId = assessmentId;
		history.transitionSequence = sequence;
		history.fromStatus = fromStatus;
		history.toStatus = toStatus;
		history.reasonCode = reasonCode;
		history.changedAt = changedAt;
		return history;
	}

	public UUID getId() {
		return id;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public int getTransitionSequence() {
		return transitionSequence;
	}

	public String getFromStatus() {
		return fromStatus;
	}

	public String getToStatus() {
		return toStatus;
	}

	public String getReasonCode() {
		return reasonCode;
	}

	public Instant getChangedAt() {
		return changedAt;
	}
}
