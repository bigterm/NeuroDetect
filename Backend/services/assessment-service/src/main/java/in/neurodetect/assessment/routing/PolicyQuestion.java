package in.neurodetect.assessment.routing;

import java.util.Map;
import java.util.Set;

import in.neurodetect.assessment.assessment.PresentingConcern;

public record PolicyQuestion(
		QuestionReference reference,
		DomainCode domain,
		int priority,
		boolean requiredCore,
		boolean skippable,
		Integer minimumAgeMonths,
		Integer maximumAgeMonths,
		Set<PresentingConcern> activatingConcerns,
		Map<String, String> requiredAnswers,
		ResponseSchema responseSchema,
		String explanationCode,
		AdaptiveMetadata adaptiveMetadata) {

	public PolicyQuestion(
			QuestionReference reference,
			DomainCode domain,
			int priority,
			boolean requiredCore,
			boolean skippable,
			Integer minimumAgeMonths,
			Integer maximumAgeMonths,
			Set<PresentingConcern> activatingConcerns,
			Map<String, String> requiredAnswers,
			ResponseSchema responseSchema,
			String explanationCode) {
		this(reference, domain, priority, requiredCore, skippable, minimumAgeMonths, maximumAgeMonths,
				activatingConcerns, requiredAnswers, responseSchema, explanationCode, null);
	}

	public boolean isEligible(AssessmentRoutingContext context) {
		return "ELIGIBLE".equals(eligibilityCode(context));
	}

	public String eligibilityCode(AssessmentRoutingContext context) {
		if (!context.intakeComplete()) {
			return "MISSING_INTAKE_INFORMATION";
		}
		if (minimumAgeMonths != null && context.ageMonths() < minimumAgeMonths) {
			return "AGE_BELOW_POLICY_MINIMUM";
		}
		if (maximumAgeMonths != null && context.ageMonths() > maximumAgeMonths) {
			return "AGE_ABOVE_POLICY_MAXIMUM";
		}
		if (!requiredCore && !activatingConcerns.isEmpty()
				&& activatingConcerns.stream().noneMatch(context.presentingConcerns()::contains)) {
			return "PRESENTING_CONCERN_NOT_ACTIVATED";
		}
		for (Map.Entry<String, String> requirement : requiredAnswers.entrySet()) {
			RoutingAnswer answer = context.answers().get(requirement.getKey());
			if (answer == null || !answer.matches(requirement.getValue())) {
				return "PREREQUISITE_ANSWER_NOT_MET";
			}
		}
		return "ELIGIBLE";
	}
}
