package in.neurodetect.assessment.routing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.PresentingConcern;
import org.junit.jupiter.api.Test;

class AdaptiveRuleEngineTests {

	private final AdaptiveRuleEngine engine = new AdaptiveRuleEngine();
	private final RoutingPolicy policy = new SyntheticRoutingPolicyProvider().currentPolicy();

	@Test
	void sameStateAlwaysProducesTheSameDecision() {
		AssessmentRoutingContext context = context(
				60, Set.of(PresentingConcern.ATTENTION_CONCENTRATION), Map.of());

		assertThat(engine.decide(context, policy))
				.isEqualTo(engine.decide(context, policy));
	}

	@Test
	void mandatoryCoreQuestionsArePrioritized() {
		RoutingResult result = engine.decide(context(
				60, Set.of(PresentingConcern.ATTENTION_CONCENTRATION), Map.of()), policy);

		assertThat(result.decisionType()).isEqualTo(DecisionType.NEXT_QUESTION);
		assertThat(result.selectedQuestion().questionId()).isEqualTo("DEV-COMMON-001");
	}

	@Test
	void syntheticConditionalFollowUpActivates() {
		Map<String, RoutingAnswer> answers = resolvedCore();
		answers.put("DEV-ASD-001", answered("YES"));

		RoutingResult result = engine.decide(context(
				60, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), answers), policy);

		assertThat(result.selectedQuestion().questionId()).isEqualTo("DEV-ASD-002");
		assertThat(result.explanationCode()).isEqualTo("SYNTHETIC_ASD_FOLLOWUP_REQUIRED");
	}

	@Test
	void negativeDomainAnswerDoesNotSuppressAnotherEligibleDomain() {
		Map<String, RoutingAnswer> answers = resolvedCore();
		answers.put("DEV-ASD-001", answered("NO"));

		RoutingResult result = engine.decide(context(
				60, Set.of(PresentingConcern.MULTIPLE_CONCERNS), answers), policy);

		assertThat(result.selectedQuestion().questionId()).isEqualTo("DEV-ADHD-001");
	}

	@Test
	void asdAdhdAndCombinedFollowUpsCanBeEligibleTogether() {
		Map<String, RoutingAnswer> answers = resolvedCore();
		answers.put("DEV-ASD-001", answered("YES"));
		answers.put("DEV-ADHD-001", answered("YES"));
		AssessmentRoutingContext context = context(
				60, Set.of(PresentingConcern.MULTIPLE_CONCERNS), answers);

		assertThat(engine.eligibleQuestions(context, policy))
				.extracting(question -> question.reference().questionId())
				.contains("DEV-ASD-002", "DEV-ADHD-002", "DEV-COMBINED-001");
	}

	@Test
	void anAnsweredQuestionIsNotAskedAgain() {
		RoutingResult result = engine.decide(context(
				60,
				Set.of(PresentingConcern.ATTENTION_CONCENTRATION),
				Map.of("DEV-COMMON-001", answered("NO"))), policy);

		assertThat(result.selectedQuestion().questionId()).isEqualTo("DEV-COMMON-002");
	}

	@Test
	void ageInapplicableQuestionIsExcluded() {
		AssessmentRoutingContext context = context(
				60, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), Map.of());

		assertThat(engine.eligibleQuestions(context, policy))
				.extracting(question -> question.reference().questionId())
				.doesNotContain("DEV-AGE-001");
	}

	@Test
	void unresolvedInformationIsPreservedAsClarification() {
		RoutingResult result = engine.decide(context(
				60,
				Set.of(PresentingConcern.SOCIAL_COMMUNICATION),
				Map.of("DEV-COMMON-001", new RoutingAnswer(AnswerStatus.UNRESOLVED, null))), policy);

		assertThat(result.decisionType()).isEqualTo(DecisionType.CLARIFICATION_REQUIRED);
		assertThat(result.selectedQuestion().questionId()).isEqualTo("DEV-COMMON-001");
	}

	@Test
	void missingIntakeReturnsInsufficientInformation() {
		RoutingResult result = engine.decide(new AssessmentRoutingContext(
				UUID.randomUUID(), null, Set.of(), Map.of()), policy);

		assertThat(result.decisionType()).isEqualTo(DecisionType.INSUFFICIENT_INFORMATION);
		assertThat(result.explanationCode()).isEqualTo("MISSING_INTAKE_INFORMATION");
	}

	@Test
	void syntheticStoppingRuleCompletesOnlyAfterEligibleItemsAreResolved() {
		Map<String, RoutingAnswer> answers = resolvedCore();
		answers.put("DEV-ASD-001", answered("NO"));

		RoutingResult result = engine.decide(context(
				60, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), answers), policy);

		assertThat(result.decisionType()).isEqualTo(DecisionType.ASSESSMENT_COMPLETED);
		assertThat(result.explanationCode()).isEqualTo("ALL_SYNTHETIC_POLICY_REQUIREMENTS_MET");
	}

	@Test
	void skippedRequiredInformationEndsAsInsufficientRatherThanNegative() {
		Map<String, RoutingAnswer> answers = resolvedCore();
		answers.put("DEV-ASD-001", new RoutingAnswer(AnswerStatus.SKIPPED, null));

		RoutingResult result = engine.decide(context(
				60, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), answers), policy);

		assertThat(result.decisionType()).isEqualTo(DecisionType.INSUFFICIENT_INFORMATION);
	}

	private AssessmentRoutingContext context(
			Integer ageMonths,
			Set<PresentingConcern> concerns,
			Map<String, RoutingAnswer> answers) {
		return new AssessmentRoutingContext(UUID.randomUUID(), ageMonths, concerns, answers);
	}

	private Map<String, RoutingAnswer> resolvedCore() {
		Map<String, RoutingAnswer> answers = new HashMap<>();
		answers.put("DEV-COMMON-001", answered("NO"));
		answers.put("DEV-COMMON-002", answered("NO"));
		answers.put("DEV-SAFETY-001", answered("NO"));
		return answers;
	}

	private RoutingAnswer answered(String value) {
		return new RoutingAnswer(AnswerStatus.ANSWERED, value);
	}
}
