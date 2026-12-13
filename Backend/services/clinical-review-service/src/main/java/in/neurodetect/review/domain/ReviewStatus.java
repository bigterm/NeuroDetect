package in.neurodetect.review.domain;

import java.util.Set;

public enum ReviewStatus {
	NOT_STARTED,
	IN_PROGRESS,
	INFORMATION_REQUESTED,
	READY_FOR_APPROVAL,
	APPROVED,
	RETURNED_FOR_REVISION,
	RELEASED;

	public boolean canTransitionTo(ReviewStatus target) {
		if (this == target) {
			return true;
		}
		return switch (this) {
			case NOT_STARTED -> target == IN_PROGRESS;
			case IN_PROGRESS -> target == INFORMATION_REQUESTED || target == READY_FOR_APPROVAL;
			case INFORMATION_REQUESTED -> target == IN_PROGRESS;
			case READY_FOR_APPROVAL -> target == APPROVED || target == RETURNED_FOR_REVISION;
			case RETURNED_FOR_REVISION -> target == IN_PROGRESS || target == READY_FOR_APPROVAL;
			case APPROVED -> target == RELEASED;
			case RELEASED -> false;
		};
	}
}
