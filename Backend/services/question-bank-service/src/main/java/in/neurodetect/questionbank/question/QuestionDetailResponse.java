package in.neurodetect.questionbank.question;

public record QuestionDetailResponse(
		String questionnaireCode,
		int version,
		String language,
		String questionId,
		int sourceQuestionNumber,
		String text,
		String responseFormat,
		ClinicalReviewStatus clinicalReviewStatus) {
}
