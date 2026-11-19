package in.neurodetect.questionbank.questionnaire;

public record QuestionnaireMetadataResponse(
		String code,
		String name,
		QuestionnaireCategory category,
		RespondentType respondentType,
		Integer publishedVersion) {
}
