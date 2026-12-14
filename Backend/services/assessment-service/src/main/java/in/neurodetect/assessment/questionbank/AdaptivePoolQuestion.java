package in.neurodetect.assessment.questionbank;

import java.util.List;

public record AdaptivePoolQuestion(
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
		List<AdaptivePoolOption> options) {

	public AdaptivePoolQuestion {
		options = options == null ? List.of() : List.copyOf(options);
	}

	public record AdaptivePoolOption(
			String code,
			int order,
			String label,
			String voiceReadableLabel,
			String signalCategory,
			int scoringWeight,
			boolean uncertain,
			boolean notApplicable) {}
}
