package in.neurodetect.cases.domain;

public enum CaseStatus {
	SUBMITTED,
	AWAITING_ASSIGNMENT,
	ASSIGNED,
	UNDER_REVIEW,
	REVIEW_COMPLETED,
	CLOSED;

	public boolean canTransitionTo(CaseStatus target) {
		if (this == target) return true;
		return switch (this) {
			case SUBMITTED -> target == AWAITING_ASSIGNMENT || target == ASSIGNED || target == CLOSED;
			case AWAITING_ASSIGNMENT -> target == ASSIGNED || target == CLOSED;
			case ASSIGNED -> target == UNDER_REVIEW || target == AWAITING_ASSIGNMENT || target == CLOSED;
			case UNDER_REVIEW -> target == ASSIGNED || target == AWAITING_ASSIGNMENT || target == CLOSED;
			case REVIEW_COMPLETED -> target == CLOSED;
			case CLOSED -> target == AWAITING_ASSIGNMENT; // Allow admin reopening
		};
	}
}
