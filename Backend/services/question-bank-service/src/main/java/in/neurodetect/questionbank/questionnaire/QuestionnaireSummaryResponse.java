package in.neurodetect.questionbank.questionnaire;

import java.util.UUID;

public record QuestionnaireSummaryResponse(
		UUID id,
		String code,
		String name,
		String description,
		QuestionnaireCategory category,
		Integer minimumAgeMonths,
		Integer maximumAgeMonths,
		int publishedVersion) {

	public QuestionnaireSummaryResponse(
			String code,
			String name,
			QuestionnaireCategory category,
			int publishedVersion) {
		this(null, code, name, null, category, null, null, publishedVersion);
	}
}
