package in.neurodetect.questionbank.question;

public record QuestionResponse(
		String questionId,
		int sourceQuestionNumber,
		String text,
		String responseFormat,
		ClinicalReviewStatus clinicalReviewStatus) {
}
