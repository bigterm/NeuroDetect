package in.neurodetect.assessment.routing;

import in.neurodetect.assessment.assessment.AnswerStatus;

public record RoutingAnswer(AnswerStatus status, String normalizedValue) {

	public boolean isResolved() {
		return status == AnswerStatus.ANSWERED || status == AnswerStatus.NOT_APPLICABLE;
	}

	public boolean matches(String expectedValue) {
		return status == AnswerStatus.ANSWERED && expectedValue.equals(normalizedValue);
	}
}
