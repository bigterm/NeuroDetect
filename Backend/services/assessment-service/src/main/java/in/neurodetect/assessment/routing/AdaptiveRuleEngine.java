package in.neurodetect.assessment.routing;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.DomainCoverageStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class AdaptiveRuleEngine {

	private final AdaptiveCatEngine adaptiveCatEngine;

	public AdaptiveRuleEngine() {
		this(new AdaptiveCatEngine());
	}

	@Autowired
	public AdaptiveRuleEngine(AdaptiveCatEngine adaptiveCatEngine) {
		this.adaptiveCatEngine = adaptiveCatEngine;
	}

	public AdaptiveBeliefState evaluateAdaptiveBelief(AssessmentRoutingContext context, RoutingPolicy policy) {
		return adaptiveCatEngine.evaluateBelief(context, policy);
	}

	public RoutingResult decide(AssessmentRoutingContext context, RoutingPolicy policy) {
		if (policy.hasAdaptiveMetadata()) {
			return adaptiveCatEngine.decide(context, policy);
		}
		if (!context.intakeComplete()) {
			return RoutingResult.withoutQuestion(
					DecisionType.INSUFFICIENT_INFORMATION,
					"MISSING_INTAKE_INFORMATION");
		}

		for (PolicyQuestion question : policy.questions()) {
			RoutingAnswer answer = context.answers().get(question.reference().questionId());
			if (answer != null && answer.status() == AnswerStatus.UNRESOLVED) {
				return RoutingResult.clarification(question);
			}
		}

		RoutingAnswer escalationAnswer = policy.syntheticEscalationQuestionId() == null
				? null
				: context.answers().get(policy.syntheticEscalationQuestionId());
		if (escalationAnswer != null && escalationAnswer.matches("YES")) {
			return RoutingResult.withoutQuestion(
					DecisionType.CLINICAL_ESCALATION_REQUIRED,
					"SYNTHETIC_ESCALATION_TEST_TRIGGERED");
		}

		List<PolicyQuestion> eligible = eligibleQuestions(context, policy);
		for (PolicyQuestion question : eligible) {
			if (!context.answers().containsKey(question.reference().questionId())) {
				return RoutingResult.next(question);
			}
		}

		boolean skippedRequiredInformation = eligible.stream()
				.map(question -> context.answers().get(question.reference().questionId()))
				.anyMatch(answer -> answer != null && answer.status() == AnswerStatus.SKIPPED);
		if (skippedRequiredInformation) {
			return RoutingResult.withoutQuestion(
					DecisionType.INSUFFICIENT_INFORMATION,
					"SYNTHETIC_REQUIRED_INFORMATION_SKIPPED");
		}

		return RoutingResult.withoutQuestion(
				DecisionType.ASSESSMENT_COMPLETED,
				policy.status() == PolicyStatus.SYNTHETIC_TEST_ONLY
						? "ALL_SYNTHETIC_POLICY_REQUIREMENTS_MET"
						: "ALL_POLICY_REQUIREMENTS_MET");
	}

	public List<PolicyQuestion> eligibleQuestions(AssessmentRoutingContext context, RoutingPolicy policy) {
		if (!context.intakeComplete()) {
			return List.of();
		}
		return policy.questions().stream()
				.filter(question -> question.isEligible(context))
				.sorted(java.util.Comparator
						.comparing((PolicyQuestion question) -> !question.requiredCore())
						.thenComparing((PolicyQuestion question) ->
								java.util.Collections.disjoint(
										question.activatingConcerns(),
										context.presentingConcerns()))
								.thenComparingInt(PolicyQuestion::priority)
								.thenComparing(question -> question.reference().questionId()))
				.toList();
	}

	public List<CoverageResult> calculateCoverage(AssessmentRoutingContext context, RoutingPolicy policy) {
		Map<DomainCode, List<PolicyQuestion>> byDomain = new EnumMap<>(DomainCode.class);
		for (PolicyQuestion question : eligibleQuestions(context, policy)) {
			byDomain.computeIfAbsent(question.domain(), ignored -> new ArrayList<>()).add(question);
		}

		List<CoverageResult> results = new ArrayList<>();
		for (DomainCode domain : DomainCode.values()) {
			List<PolicyQuestion> applicable = byDomain.getOrDefault(domain, List.of());
			int resolved = 0;
			boolean unresolved = false;
			for (PolicyQuestion question : applicable) {
				RoutingAnswer answer = context.answers().get(question.reference().questionId());
				if (answer != null && answer.isResolved()) {
					resolved++;
				}
				else if (answer != null
						&& (answer.status() == AnswerStatus.SKIPPED || answer.status() == AnswerStatus.UNRESOLVED)) {
					unresolved = true;
				}
			}

			DomainCoverageStatus status;
			if (applicable.isEmpty() || resolved == 0 && !unresolved) {
				status = DomainCoverageStatus.NOT_ASSESSED;
			}
			else if (unresolved) {
				status = DomainCoverageStatus.UNRESOLVED;
			}
			else if (resolved < applicable.size()) {
				status = DomainCoverageStatus.PARTIAL;
			}
			else {
				status = DomainCoverageStatus.SATISFIED_BY_POLICY;
			}
			results.add(new CoverageResult(domain, status, resolved, applicable.size()));
		}
		return List.copyOf(results);
	}
}
