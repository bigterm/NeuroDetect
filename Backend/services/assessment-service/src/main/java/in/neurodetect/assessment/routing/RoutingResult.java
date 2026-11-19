package in.neurodetect.assessment.routing;

public record RoutingResult(
		DecisionType decisionType,
		QuestionReference selectedQuestion,
		String explanationCode) {

	public static RoutingResult next(PolicyQuestion question) {
		return new RoutingResult(
				DecisionType.NEXT_QUESTION,
				question.reference(),
				question.explanationCode());
	}

	public static RoutingResult clarification(PolicyQuestion question) {
		return new RoutingResult(
				DecisionType.CLARIFICATION_REQUIRED,
				question.reference(),
				"SYNTHETIC_CLARIFICATION_REQUIRED");
	}

	public static RoutingResult withoutQuestion(DecisionType type, String explanationCode) {
		return new RoutingResult(type, null, explanationCode);
	}
}
