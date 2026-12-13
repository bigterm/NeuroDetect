package in.neurodetect.conversation.llm;

public record AnswerInterpretation(
		InterpretationType interpretationType,
		String candidateOptionCode,
		String candidateOptionLabel,
		String detectedLanguage,
		String clarificationText,
		String command,
		String rawOutput) {

	public static AnswerInterpretation candidate(
			String optionCode,
			String optionLabel,
			String language,
			String rawOutput) {
		return new AnswerInterpretation(
				InterpretationType.CANDIDATE_ANSWER,
				optionCode,
				optionLabel,
				language,
				null,
				null,
				rawOutput);
	}

	public static AnswerInterpretation clarification(
			String text,
			String language,
			String rawOutput) {
		return new AnswerInterpretation(
				InterpretationType.NEEDS_CLARIFICATION,
				null,
				null,
				language,
				text,
				null,
				rawOutput);
	}

	public static AnswerInterpretation unmappable(
			String text,
			String language,
			String rawOutput) {
		return new AnswerInterpretation(
				InterpretationType.UNMAPPABLE,
				null,
				null,
				language,
				text,
				null,
				rawOutput);
	}

	public static AnswerInterpretation userCommand(
			String command,
			String language,
			String rawOutput) {
		return new AnswerInterpretation(
				InterpretationType.USER_COMMAND,
				null,
				null,
				language,
				null,
				command,
				rawOutput);
	}

	public static AnswerInterpretation safetyReview(
			String text,
			String language,
			String rawOutput) {
		return new AnswerInterpretation(
				InterpretationType.SAFETY_REVIEW_NEEDED,
				null,
				null,
				language,
				text,
				null,
				rawOutput);
	}
}
