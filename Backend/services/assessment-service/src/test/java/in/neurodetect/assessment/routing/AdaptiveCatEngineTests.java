package in.neurodetect.assessment.routing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.PresentingConcern;
import org.junit.jupiter.api.Test;

class AdaptiveCatEngineTests {

	private final AdaptiveCatEngine engine = new AdaptiveCatEngine();

	@Test
	void enforcesAgeGatingSoToddlersNeverReceiveSchoolAgeItems() {
		RoutingPolicy policy = buildAdaptivePolicy();
		AssessmentRoutingContext toddlerCtx = new AssessmentRoutingContext(
				UUID.randomUUID(), 30, Set.of(PresentingConcern.ATTENTION_CONCENTRATION), Map.of());

		RoutingResult first = engine.decide(toddlerCtx, policy);
		assertThat(first.decisionType()).isEqualTo(DecisionType.NEXT_QUESTION);
		PolicyQuestion chosen = policy.question(first.selectedQuestion().questionId());
		assertThat(chosen.minimumAgeMonths()).isLessThanOrEqualTo(30);
		assertThat(chosen.reference().questionId()).doesNotStartWith("SCHOOL-");
	}

	@Test
	void convergesConfidentlyToAsdAndProbesSafetyFlagsBeforeStopping() {
		RoutingPolicy policy = buildAdaptivePolicy();
		Map<String, RoutingAnswer> answers = new HashMap<>();
		UUID assessmentId = UUID.randomUUID();
		int steps = 0;
		RoutingResult last = null;

		while (steps < 30) {
			AssessmentRoutingContext ctx = new AssessmentRoutingContext(
					assessmentId, 72, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), Map.copyOf(answers));
			last = engine.decide(ctx, policy);
			if (last.decisionType() == DecisionType.ASSESSMENT_COMPLETED) {
				break;
			}
			String qId = last.selectedQuestion().questionId();
			PolicyQuestion pq = policy.question(qId);
			String answer = "ASD".equals(pq.adaptiveMetadata().category()) ? "YES" : "NO";
			if (pq.adaptiveMetadata().redFlag()) {
				answer = "NO";
			}
			answers.put(qId, new RoutingAnswer(AnswerStatus.ANSWERED, answer));
			steps++;
		}

		assertThat(last).isNotNull();
		assertThat(last.decisionType()).isEqualTo(DecisionType.ASSESSMENT_COMPLETED);
		assertThat(steps).isBetween(AdaptiveCatEngine.MIN_QUESTIONS, AdaptiveCatEngine.MAX_QUESTIONS);

		AdaptiveBeliefState finalState = engine.evaluateBelief(
				new AssessmentRoutingContext(assessmentId, 72, Set.of(PresentingConcern.SOCIAL_COMMUNICATION), answers),
				policy);
		assertThat(finalState.leadingCategory()).isEqualTo("ASD");
		assertThat(finalState.confidence()).isGreaterThanOrEqualTo(0.80);
		assertThat(finalState.topTriggerQuestionIds()).isNotEmpty();
	}

	@Test
	void switchesCategoriesAndSelectsDifferentialItemsWhenConfidenceIsAmbiguous() {
		RoutingPolicy policy = buildAdaptivePolicy();
		Map<String, RoutingAnswer> answers = new HashMap<>();
		UUID assessmentId = UUID.randomUUID();
		boolean selectedDifferential = false;
		Set<String> categoriesAsked = new java.util.HashSet<>();

		for (int i = 0; i < 16; i++) {
			AssessmentRoutingContext ctx = new AssessmentRoutingContext(
					assessmentId, 96, Set.of(PresentingConcern.MULTIPLE_CONCERNS), Map.copyOf(answers));
			RoutingResult res = engine.decide(ctx, policy);
			if (res.decisionType() == DecisionType.ASSESSMENT_COMPLETED) {
				break;
			}
			PolicyQuestion pq = policy.question(res.selectedQuestion().questionId());
			categoriesAsked.add(pq.adaptiveMetadata().category());
			if (pq.adaptiveMetadata().differential()) {
				selectedDifferential = true;
			}
			// Simulate mixed ASD + ADHD child -> positive on ASD, ADHD, and ASD+ADHD comorbidity items
			answers.put(pq.reference().questionId(), new RoutingAnswer(AnswerStatus.ANSWERED, "YES"));
		}

		assertThat(selectedDifferential).isTrue();
		assertThat(categoriesAsked.size()).isGreaterThanOrEqualTo(2);

		AdaptiveBeliefState belief = engine.evaluateBelief(
				new AssessmentRoutingContext(assessmentId, 96, Set.of(PresentingConcern.MULTIPLE_CONCERNS), answers),
				policy);
		assertThat(belief.leadingCategory()).isEqualTo("ASD_ADHD");
		assertThat(belief.categorySwitched()).isTrue();
		assertThat(belief.redFlagCount()).isGreaterThanOrEqualTo(1);
	}

	@Test
	void doesNotConvertNotSureIntoNegativeNormalAnswer() {
		RoutingPolicy policy = buildAdaptivePolicy();
		Map<String, RoutingAnswer> answers = new HashMap<>();
		answers.put("ASD-001", new RoutingAnswer(AnswerStatus.ANSWERED, "NOT_SURE"));
		answers.put("ASD-002", new RoutingAnswer(AnswerStatus.ANSWERED, "NOT_SURE"));
		answers.put("ADHD-003", new RoutingAnswer(AnswerStatus.ANSWERED, "NOT_SURE"));

		AdaptiveBeliefState belief = engine.evaluateBelief(
				new AssessmentRoutingContext(UUID.randomUUID(), 72, Set.of(PresentingConcern.NOT_SURE), answers),
				policy);

		assertThat(belief.uncertainCount()).isEqualTo(3);
		assertThat(belief.uncertainRatio()).isEqualTo(1.0);
		assertThat(belief.healthyProbability()).isLessThan(0.40);
		assertThat(belief.sufficientToStop()).isFalse();
	}

	@Test
	void stopsAtHardCapMaxQuestionsEvenUnderContradictoryAnswers() {
		RoutingPolicy policy = buildAdaptivePolicy();
		Map<String, RoutingAnswer> answers = new HashMap<>();
		UUID assessmentId = UUID.randomUUID();
		int steps = 0;

		while (steps < 40) {
			AssessmentRoutingContext ctx = new AssessmentRoutingContext(
					assessmentId, 84, Set.of(PresentingConcern.NOT_SURE), Map.copyOf(answers));
			RoutingResult res = engine.decide(ctx, policy);
			if (res.decisionType() == DecisionType.ASSESSMENT_COMPLETED) {
				break;
			}
			answers.put(res.selectedQuestion().questionId(),
					new RoutingAnswer(AnswerStatus.ANSWERED, steps % 2 == 0 ? "NOT_SURE" : "NO"));
			steps++;
		}

		assertThat(steps).isEqualTo(AdaptiveCatEngine.MAX_QUESTIONS);
	}

	private RoutingPolicy buildAdaptivePolicy() {
		List<PolicyQuestion> qs = new ArrayList<>();
		ResponseSchema schema = new ResponseSchema("SINGLE_CHOICE", Set.of("YES", "NO", "NOT_SURE", "NOT_APPLICABLE"), false);

		// 12 ASD questions across domains
		String[] asdDomains = {"Social interaction", "Communication", "Shared attention", "Repetitive behavior", "Routine and flexibility", "Sensory responses"};
		for (int i = 1; i <= 12; i++) {
			String id = String.format("ASD-%03d", i);
			qs.add(new PolicyQuestion(
					new QuestionReference(id, "CASST_ASD_PARENT", 2),
					DomainCode.SOCIAL_COMMUNICATION,
					i, false, false, 18, 216,
					Set.of(PresentingConcern.SOCIAL_COMMUNICATION, PresentingConcern.MULTIPLE_CONCERNS, PresentingConcern.NOT_SURE),
					Map.of(), schema, "ADAPTIVE",
					new AdaptiveMetadata("ASD", asdDomains[i % asdDomains.length], false, false, false, "GENERAL", 1.0,
							Map.of("YES", "ASD", "NO", "NORMAL", "NOT_SURE", "UNCERTAIN", "NOT_APPLICABLE", "NOT_APPLICABLE"))));
		}

		// 10 ADHD questions (including 2 school-age-only items)
		String[] adhdDomains = {"Attention & distractibility", "Hyperactivity", "Impulsivity", "Executive function & organization"};
		for (int i = 1; i <= 10; i++) {
			String id = i <= 2 ? String.format("SCHOOL-ADHD-%03d", i) : String.format("ADHD-%03d", i);
			int minAge = i <= 2 ? 60 : 24;
			qs.add(new PolicyQuestion(
					new QuestionReference(id, "CASST_ADHD_PARENT", 2),
					DomainCode.INATTENTION,
					20 + i, false, false, minAge, 216,
					Set.of(PresentingConcern.ATTENTION_CONCENTRATION, PresentingConcern.MULTIPLE_CONCERNS, PresentingConcern.NOT_SURE),
					Map.of(), schema, "ADAPTIVE",
					new AdaptiveMetadata("ADHD", adhdDomains[i % adhdDomains.length], false, false, false, "SCHOOL_OUTSIDE", 1.0,
							Map.of("YES", "ADHD", "NO", "NORMAL", "NOT_SURE", "UNCERTAIN", "NOT_APPLICABLE", "NOT_APPLICABLE"))));
		}

		// 8 Differential / ASD+ADHD Comorbidity items
		for (int i = 1; i <= 8; i++) {
			String id = String.format("COM-%03d", i);
			String yesSig = i <= 4 ? "ASD+ADHD" : (i % 2 == 0 ? "ASD" : "ADHD");
			qs.add(new PolicyQuestion(
					new QuestionReference(id, "CASST_COMBINED_PARENT", 2),
					DomainCode.COMBINED_CONTEXT,
					40 + i, true, false, 24, 216,
					Set.of(PresentingConcern.values()),
					Map.of(), schema, "ADAPTIVE",
					new AdaptiveMetadata("COMBINED", i <= 4 ? "ASD+ADHD comorbidity" : "ASD vs ADHD differential", true, false, false, "MULTI_SETTING", 1.5,
							Map.of("YES", yesSig, "NO", "NORMAL", "NOT_SURE", "UNCERTAIN", "NOT_APPLICABLE", "NOT_APPLICABLE"))));
		}

		// 3 Red-flag / Medical rule-out safety items
		for (int i = 1; i <= 3; i++) {
			String id = String.format("SAFE-%03d", i);
			qs.add(new PolicyQuestion(
					new QuestionReference(id, "CASST_ASD_PARENT", 2),
					DomainCode.SAFETY_REVIEW,
					60 + i, true, false, 18, 216,
					Set.of(PresentingConcern.values()),
					Map.of(), schema, "ADAPTIVE",
					new AdaptiveMetadata("ASD", "Safety & functional impact", false, true, true, "GENERAL", 1.3,
							Map.of("YES", "SAFETY_FLAG", "NO", "CONTEXT_MEDICAL", "NOT_SURE", "UNCERTAIN", "NOT_APPLICABLE", "NOT_APPLICABLE"))));
		}

		return new RoutingPolicy("CAREGIVER-SCREENING-CASST_COMBINED_PARENT", 2, PolicyStatus.APPROVED, qs, null);
	}
}
