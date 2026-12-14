package in.neurodetect.assessment.assessment;

import java.util.List;

import in.neurodetect.assessment.questionbank.QuestionOption;

public record QuestionResponse(
		String questionId,
		String questionnaireCode,
		int questionnaireVersion,
		String language,
		String text,
		String responseFormat,
		List<QuestionOption> options,
		String contentStatus,
		String voiceReadableText,
		String exampleText) {

	public QuestionResponse(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String language,
			String text,
			String responseFormat,
			List<QuestionOption> options,
			String contentStatus) {
		this(questionId, questionnaireCode, questionnaireVersion, language, text, responseFormat,
				options, contentStatus, text, null);
	}
}
