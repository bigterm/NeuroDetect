package in.neurodetect.questionbank.question;

import java.util.List;

public record QuestionPageResponse(
		String questionnaireCode,
		int version,
		String language,
		int page,
		int size,
		long totalElements,
		int totalPages,
		List<QuestionResponse> questions) {
}
