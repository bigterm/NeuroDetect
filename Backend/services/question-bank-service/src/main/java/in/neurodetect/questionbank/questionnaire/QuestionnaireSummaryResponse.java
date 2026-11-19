package in.neurodetect.questionbank.questionnaire;

public record QuestionnaireSummaryResponse(
		String code,
		String name,
		QuestionnaireCategory category,
		int publishedVersion) {
}
