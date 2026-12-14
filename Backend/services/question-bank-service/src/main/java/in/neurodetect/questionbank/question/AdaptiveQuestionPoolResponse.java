package in.neurodetect.questionbank.question;

import java.util.List;

public record AdaptiveQuestionPoolResponse(
		String language,
		Integer ageMonths,
		String categoryFilter,
		int totalQuestions,
		List<AdaptiveQuestionItem> questions) {

	public AdaptiveQuestionPoolResponse {
		questions = questions == null ? List.of() : List.copyOf(questions);
	}

	public record AdaptiveQuestionItem(
			String questionnaireCode,
			int version,
			String category,
			String questionId,
			String canonicalAlias,
			int displayOrder,
			String primaryDomain,
			int minAgeMonths,
			int maxAgeMonths,
			boolean differential,
			boolean redFlag,
			boolean medicalRuleOut,
			String settingContext,
			double informationWeight,
			String duplicateOfCanonicalId,
			String text,
			String voiceReadableText,
			String exampleText,
			String approvedHelpText,
			String responseFormat,
			List<AdaptiveOptionItem> options) {

		public AdaptiveQuestionItem {
			options = options == null ? List.of() : List.copyOf(options);
		}
	}

	public record AdaptiveOptionItem(
			String code,
			int order,
			String label,
			String voiceReadableLabel,
			String signalCategory,
			int scoringWeight,
			boolean uncertain,
			boolean notApplicable) {}
}
