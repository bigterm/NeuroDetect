package in.neurodetect.assessment.routing;

import java.util.Objects;
import java.util.regex.Pattern;

public record QuestionReference(
		String questionId,
		String questionnaireCode,
		int questionnaireVersion) {

	private static final Pattern QUESTION_ID = Pattern.compile("[A-Z][A-Z0-9-]{2,99}");
	private static final Pattern QUESTIONNAIRE_CODE = Pattern.compile("[A-Z][A-Z0-9_]{2,99}");

	public QuestionReference {
		Objects.requireNonNull(questionId, "questionId");
		Objects.requireNonNull(questionnaireCode, "questionnaireCode");
		if (!QUESTION_ID.matcher(questionId).matches()) {
			throw new IllegalArgumentException("Invalid canonical question ID");
		}
		if (!QUESTIONNAIRE_CODE.matcher(questionnaireCode).matches()) {
			throw new IllegalArgumentException("Invalid questionnaire code");
		}
		if (questionnaireVersion < 1) {
			throw new IllegalArgumentException("Questionnaire version must be positive");
		}
	}
}
