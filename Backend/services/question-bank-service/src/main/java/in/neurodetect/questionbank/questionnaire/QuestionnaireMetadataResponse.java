package in.neurodetect.questionbank.questionnaire;

import java.util.UUID;

public record QuestionnaireMetadataResponse(
		UUID id,
		String code,
		String name,
		String description,
		QuestionnaireCategory category,
		RespondentType respondentType,
		Integer minimumAgeMonths,
		Integer maximumAgeMonths,
		Integer publishedVersion) {

	public QuestionnaireMetadataResponse(
			String code,
			String name,
			QuestionnaireCategory category,
			RespondentType respondentType,
			Integer publishedVersion) {
		this(null, code, name, null, category, respondentType, null, null, publishedVersion);
	}
}
