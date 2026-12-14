package in.neurodetect.questionbank.question;

import java.util.List;

public record QuestionContractResponse(
		String questionnaireCode,
		int version,
		String language,
		String questionId,
		int sourceQuestionNumber,
		String text,
		String responseFormat,
		List<QuestionOptionResponse> options,
		String contentStatus,
		ClinicalReviewStatus clinicalReviewStatus,
		String voiceReadableText,
		String exampleText) {

	public QuestionContractResponse {
		options = options == null ? List.of() : List.copyOf(options);
	}

	public QuestionContractResponse(
			String questionnaireCode,
			int version,
			String language,
			String questionId,
			int sourceQuestionNumber,
			String text,
			String responseFormat,
			List<QuestionOptionResponse> options,
			String contentStatus,
			ClinicalReviewStatus clinicalReviewStatus) {
		this(questionnaireCode, version, language, questionId, sourceQuestionNumber, text, responseFormat,
				options, contentStatus, clinicalReviewStatus, text, null);
	}
}
