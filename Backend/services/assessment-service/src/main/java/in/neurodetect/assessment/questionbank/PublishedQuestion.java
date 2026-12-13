package in.neurodetect.assessment.questionbank;

public record PublishedQuestion(
		String questionId,
		int displayOrder,
		String primaryDomain,
		String responseFormat) {
}
