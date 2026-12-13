package in.neurodetect.questionbank.question;

public record QuestionResponse(
		String questionId,
		int sourceQuestionNumber,
		int displayOrder,
		String primaryDomain,
		String text,
		String responseFormat,
		ClinicalReviewStatus clinicalReviewStatus) {
}
