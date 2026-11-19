package in.neurodetect.assessment.assessment;

import java.util.List;

public record QuestionResponse(
		String questionId,
		String questionnaireCode,
		int questionnaireVersion,
		String language,
		String text,
		String responseFormat,
		List<String> options,
		String contentStatus) {
}
