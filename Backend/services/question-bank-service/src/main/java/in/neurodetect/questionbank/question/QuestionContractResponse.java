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
		ClinicalReviewStatus clinicalReviewStatus) {

	public QuestionContractResponse {
		options = options == null ? List.of() : List.copyOf(options);
	}
}
