package in.neurodetect.questionbank.question;

import java.util.List;

import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;

public record DevelopmentQuestionPageResponse(
		boolean provisionalContent,
		String questionnaireCode,
		int version,
		QuestionnaireVersionStatus versionStatus,
		String language,
		int page,
		int size,
		long totalElements,
		int totalPages,
		List<QuestionResponse> questions) {
}
