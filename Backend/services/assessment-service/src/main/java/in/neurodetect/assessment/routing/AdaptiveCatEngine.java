package in.neurodetect.assessment.routing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.PresentingConcern;
import org.springframework.stereotype.Component;

/**
 * Bayesian Computerized Adaptive Testing (CAT) engine for the 733-question NeuroDetect bank.
 *
 * Maintains a live posterior over {ASD, ADHD, ASD_ADHD, HEALTHY}, picks the next age-eligible
 * question maximizing expected information gain + domain diversity, automatically switches to
 * differential / opposite-category questions when confidence or top-2 margin is low, probes
 * medical/safety red flags before stopping, and halts cleanly between 12 and 25 questions.
 */
@Component
public class AdaptiveCatEngine {

	public static final int MIN_QUESTIONS = 12;
	public static final int MAX_QUESTIONS = 25;
	public static final double CONFIDENT_STOP_PROBABILITY = 0.82;
	public static final double CONFIDENT_STOP_MARGIN = 0.25;
	public static final double SWITCH_CONFIDENCE_THRESHOLD = 0.78;
	public static final double SWITCH_MARGIN_THRESHOLD = 0.22;
	public static final int MIN_SAFETY_PROBES = 2;

	private static final int IDX_ASD = 0;
	private static final int IDX_ADHD = 1;
	private static final int IDX_BOTH = 2;
	private static final int IDX_HEALTHY = 3;
	private static final String[] LABELS = {"ASD", "ADHD", "ASD_ADHD", "HEALTHY"};

	public RoutingResult decide(AssessmentRoutingContext context, RoutingPolicy policy) {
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

		AdaptiveBeliefState belief = evaluateBelief(context, policy);

		if (belief.sufficientToStop()) {
			return RoutingResult.withoutQuestion(
					DecisionType.ASSESSMENT_COMPLETED,
					belief.stoppingReason());
		}

		List<PolicyQuestion> candidates = ageEligibleUnanswered(context, policy);
		if (candidates.isEmpty()) {
			return RoutingResult.withoutQuestion(
					DecisionType.ASSESSMENT_COMPLETED,
					"ADAPTIVE_POOL_EXHAUSTED_" + belief.leadingCategory());
		}

		PolicyQuestion best = selectNextQuestion(context, policy, belief, candidates);
		return new RoutingResult(
				DecisionType.NEXT_QUESTION,
				best.reference(),
				buildSelectionReason(belief, best));
	}

	public AdaptiveBeliefState evaluateBelief(AssessmentRoutingContext context, RoutingPolicy policy) {
		double[] probs = initialPrior(context.presentingConcerns());

		int answeredCount = 0;
		int uncertainCount = 0;
		int safetyProbedCount = 0;
		List<String> redFlagQuestionIds = new ArrayList<>();
		List<TriggerScore> triggers = new ArrayList<>();
		Set<String> categoriesProbed = new HashSet<>();

		for (PolicyQuestion question : policy.questions()) {
			RoutingAnswer answer = context.answers().get(question.reference().questionId());
			if (answer == null || answer.status() == AnswerStatus.UNRESOLVED) {
				continue;
			}
			answeredCount++;

			AdaptiveMetadata meta = question.adaptiveMetadata();
			if (meta != null) {
				categoriesProbed.add(meta.category());
				if (meta.redFlag() || meta.medicalRuleOut()) {
					safetyProbedCount++;
				}
			}

			if (answer.status() == AnswerStatus.SKIPPED || answer.status() == AnswerStatus.NOT_APPLICABLE) {
				continue;
			}

			String signal = meta != null
					? meta.signalForOption(answer.normalizedValue())
					: fallbackSignal(question, answer.normalizedValue());

			if ("UNCERTAIN".equals(signal)) {
				uncertainCount++;
				continue;
			}
			if ("NOT_APPLICABLE".equals(signal) || "CONTEXT_MEDICAL".equals(signal)) {
				continue;
			}
			if ("SAFETY_FLAG".equals(signal)) {
				redFlagQuestionIds.add(question.reference().questionId());
				triggers.add(new TriggerScore(question.reference().questionId(), 3.0));
				// Safety flag elevates clinical concern slightly without forcing ASD vs ADHD
				probs[IDX_HEALTHY] *= 0.70;
				normalize(probs);
				continue;
			}

			double weight = meta != null ? meta.informationWeight() : 1.0;
			double[] likelihood = likelihoodForSignal(signal, meta);
			for (int i = 0; i < 4; i++) {
				probs[i] *= Math.pow(likelihood[i], Math.min(1.5, Math.max(0.6, weight)));
			}
			normalize(probs);

			if ("ASD".equals(signal) || "ADHD".equals(signal) || "ASD+ADHD".equals(signal)) {
				double strength = "ASD+ADHD".equals(signal) ? 2.5 : (meta != null && meta.differential() ? 2.0 : 1.5);
				triggers.add(new TriggerScore(question.reference().questionId(), strength * weight));
			}
		}

		// Find top-1 and top-2 probabilities
		int top1 = 0;
		int top2 = 1;
		for (int i = 0; i < 4; i++) {
			if (probs[i] > probs[top1]) {
				top2 = top1;
				top1 = i;
			} else if (i != top1 && probs[i] > probs[top2]) {
				top2 = i;
			}
		}
		if (top1 == top2) {
			top2 = (top1 + 1) % 4;
			for (int i = 0; i < 4; i++) {
				if (i != top1 && probs[i] > probs[top2]) {
					top2 = i;
				}
			}
		}

		double confidence = probs[top1];
		double margin = probs[top1] - probs[top2];
		double entropy = shannonEntropy(probs);
		double uncertainRatio = answeredCount == 0 ? 0.0 : (double) uncertainCount / answeredCount;

		boolean categorySwitched = categoriesProbed.size() >= 2;
		String leading = LABELS[top1];
		String pathway = determinePathway(answeredCount, leading, confidence, margin, safetyProbedCount);

		boolean sufficientToStop = false;
		String stoppingReason = "CONTINUE_ADAPTIVE_SCREENING";

		if (answeredCount >= MAX_QUESTIONS) {
			sufficientToStop = true;
			stoppingReason = "ADAPTIVE_MAX_QUESTIONS_" + leading;
		} else if (answeredCount >= MIN_QUESTIONS
				&& confidence >= CONFIDENT_STOP_PROBABILITY
				&& margin >= CONFIDENT_STOP_MARGIN
				&& safetyProbedCount >= MIN_SAFETY_PROBES
				&& uncertainRatio <= 0.30) {
			sufficientToStop = true;
			stoppingReason = "ADAPTIVE_CONFIDENT_" + leading;
		}

		List<String> topTriggers = triggers.stream()
				.sorted(Comparator.comparingDouble(TriggerScore::score).reversed())
				.map(TriggerScore::questionId)
				.distinct()
				.limit(5)
				.toList();

		return new AdaptiveBeliefState(
				round4(probs[IDX_ASD]),
				round4(probs[IDX_ADHD]),
				round4(probs[IDX_BOTH]),
				round4(probs[IDX_HEALTHY]),
				leading,
				round4(confidence),
				round4(margin),
				round4(entropy),
				answeredCount,
				uncertainCount,
				round4(uncertainRatio),
				redFlagQuestionIds.size(),
				redFlagQuestionIds,
				pathway,
				categorySwitched,
				sufficientToStop,
				stoppingReason,
				topTriggers);
	}

	private PolicyQuestion selectNextQuestion(
			AssessmentRoutingContext context,
			RoutingPolicy policy,
			AdaptiveBeliefState belief,
			List<PolicyQuestion> candidates) {

		Map<String, Integer> domainCounts = new HashMap<>();
		int safetyProbedCount = 0;
		for (PolicyQuestion q : policy.questions()) {
			if (context.answers().containsKey(q.reference().questionId())) {
				String dKey = q.adaptiveMetadata() != null && q.adaptiveMetadata().rawDomain() != null
						? q.adaptiveMetadata().rawDomain()
						: q.domain().name();
				domainCounts.merge(dKey, 1, Integer::sum);
				if (q.adaptiveMetadata() != null && (q.adaptiveMetadata().redFlag() || q.adaptiveMetadata().medicalRuleOut())) {
					safetyProbedCount++;
				}
			}
		}

		double[] currentProbs = {
				belief.asdProbability(),
				belief.adhdProbability(),
				belief.asdAdhdProbability(),
				belief.healthyProbability()
		};
		double currentEntropy = shannonEntropy(currentProbs);
		int answered = belief.answeredCount();
		boolean needSafetyProbe = answered >= 5 && safetyProbedCount < MIN_SAFETY_PROBES && (answered == 5 || answered == 9 || answered == 11);
		boolean needCategorySwitchOrDiff = answered >= 5
				&& (belief.confidence() < SWITCH_CONFIDENCE_THRESHOLD || belief.topTwoMargin() < SWITCH_MARGIN_THRESHOLD);

		PolicyQuestion best = candidates.getFirst();
		double bestScore = Double.NEGATIVE_INFINITY;

		for (PolicyQuestion candidate : candidates) {
			AdaptiveMetadata meta = candidate.adaptiveMetadata();
			double infoGain = expectedInformationGain(currentProbs, currentEntropy, meta);

			String dKey = (meta != null && meta.rawDomain() != null) ? meta.rawDomain() : candidate.domain().name();
			int askedInDomain = domainCounts.getOrDefault(dKey, 0);
			double diversityMultiplier = 1.0 / (1.0 + 0.65 * askedInDomain);

			double stageBonus = 0.0;
			if (meta != null) {
				if (needSafetyProbe && (meta.redFlag() || meta.medicalRuleOut())) {
					stageBonus += meta.redFlag() ? 2.5 : 1.5;
				} else if (needCategorySwitchOrDiff) {
					if (meta.differential()) {
						stageBonus += 1.25;
					}
					// If leading is ASD, probe ADHD/COMBINED; if leading is ADHD, probe ASD/COMBINED
					if ("ASD".equals(belief.leadingCategory()) && ("ADHD".equals(meta.category()) || "COMBINED".equals(meta.category()))) {
						stageBonus += 0.75;
					} else if ("ADHD".equals(belief.leadingCategory()) && ("ASD".equals(meta.category()) || "COMBINED".equals(meta.category()))) {
						stageBonus += 0.75;
					} else if ("ASD_ADHD".equals(belief.leadingCategory()) && "COMBINED".equals(meta.category())) {
						stageBonus += 1.1;
					}
				} else if (answered < 5) {
					// Initial triage: favor clear core ASD/ADHD/COMBINED items matching presenting concern
					if (!meta.medicalRuleOut() && !meta.redFlag()) {
						stageBonus += 0.4;
					}
					if (!java.util.Collections.disjoint(candidate.activatingConcerns(), context.presentingConcerns())) {
						stageBonus += 0.5;
					}
				} else {
					// Follow-up along leading hypothesis
					if (matchesLeading(meta.category(), belief.leadingCategory())) {
						stageBonus += 0.6;
					}
				}

				// If caregiver has high uncertainty, prefer clear non-medical items with higher information weight
				if (belief.uncertainRatio() > 0.35 && meta.informationWeight() >= 1.0 && !meta.medicalRuleOut()) {
					stageBonus += 0.3;
				}
			}

			double weight = meta != null ? meta.informationWeight() : 1.0;
			double totalScore = (infoGain * 3.0 + 0.15 * weight) * diversityMultiplier + stageBonus;

			if (totalScore > bestScore
					|| (Math.abs(totalScore - bestScore) < 1e-9
					&& candidate.reference().questionId().compareTo(best.reference().questionId()) < 0)) {
				bestScore = totalScore;
				best = candidate;
			}
		}

		return best;
	}

	private double expectedInformationGain(double[] currentProbs, double currentEntropy, AdaptiveMetadata meta) {
		if (meta == null || meta.optionSignals().isEmpty()) {
			return 0.05;
		}
		List<String> informativeSignals = meta.optionSignals().values().stream()
				.filter(sig -> "ASD".equals(sig) || "ADHD".equals(sig) || "ASD+ADHD".equals(sig) || "NORMAL".equals(sig))
				.distinct()
				.toList();
		if (informativeSignals.size() < 2) {
			return 0.04;
		}

		double expectedPosteriorEntropy = 0.0;
		double totalOutcomeProb = 0.0;
		for (String signal : informativeSignals) {
			double[] lik = likelihoodForSignal(signal, meta);
			double[] post = new double[4];
			double marginal = 0.0;
			for (int i = 0; i < 4; i++) {
				post[i] = currentProbs[i] * lik[i];
				marginal += post[i];
			}
			if (marginal > 1e-9) {
				for (int i = 0; i < 4; i++) {
					post[i] /= marginal;
				}
				expectedPosteriorEntropy += marginal * shannonEntropy(post);
				totalOutcomeProb += marginal;
			}
		}
		if (totalOutcomeProb <= 1e-9) {
			return 0.0;
		}
		return Math.max(0.0, currentEntropy - (expectedPosteriorEntropy / totalOutcomeProb));
	}

	private List<PolicyQuestion> ageEligibleUnanswered(AssessmentRoutingContext context, RoutingPolicy policy) {
		return policy.questions().stream()
				.filter(q -> !context.answers().containsKey(q.reference().questionId()))
				.filter(q -> q.minimumAgeMonths() == null || context.ageMonths() >= q.minimumAgeMonths())
				.filter(q -> q.maximumAgeMonths() == null || context.ageMonths() <= q.maximumAgeMonths())
				.toList();
	}

	private double[] initialPrior(Set<PresentingConcern> concerns) {
		double[] p = {0.25, 0.25, 0.20, 0.30};
		if (concerns == null || concerns.isEmpty() || concerns.contains(PresentingConcern.NOT_SURE)) {
			normalize(p);
			return p;
		}
		boolean asdConcern = concerns.contains(PresentingConcern.SOCIAL_COMMUNICATION)
				|| concerns.contains(PresentingConcern.PEER_INTERACTION)
				|| concerns.contains(PresentingConcern.ROUTINES_REPETITIVE_BEHAVIOUR)
				|| concerns.contains(PresentingConcern.SENSORY_BEHAVIOUR);
		boolean adhdConcern = concerns.contains(PresentingConcern.ATTENTION_CONCENTRATION)
				|| concerns.contains(PresentingConcern.HYPERACTIVITY_IMPULSIVITY);
		boolean multiple = concerns.contains(PresentingConcern.MULTIPLE_CONCERNS);

		if (asdConcern && adhdConcern || multiple) {
			p = new double[]{0.28, 0.28, 0.30, 0.14};
		} else if (asdConcern) {
			p = new double[]{0.44, 0.16, 0.22, 0.18};
		} else if (adhdConcern) {
			p = new double[]{0.16, 0.44, 0.22, 0.18};
		}
		normalize(p);
		return p;
	}

	private double[] likelihoodForSignal(String signal, AdaptiveMetadata meta) {
		return switch (signal) {
			case "ASD" -> new double[]{2.10, 0.72, 1.45, 0.45};
			case "ADHD" -> new double[]{0.72, 2.10, 1.45, 0.45};
			case "ASD+ADHD" -> new double[]{1.10, 1.10, 2.85, 0.32};
			case "NORMAL" -> {
				String cat = meta != null ? meta.category() : "COMBINED";
				if ("ASD".equals(cat)) {
					yield new double[]{0.62, 1.12, 0.72, 1.42};
				} else if ("ADHD".equals(cat)) {
					yield new double[]{1.12, 0.62, 0.72, 1.42};
				} else {
					yield new double[]{0.80, 0.80, 0.62, 1.48};
				}
			}
			default -> new double[]{1.0, 1.0, 1.0, 1.0};
		};
	}

	private String fallbackSignal(PolicyQuestion question, String answer) {
		if (answer == null) {
			return "CONTEXT_MEDICAL";
		}
		String a = answer.trim().toUpperCase(java.util.Locale.ROOT);
		if ("NOT_SURE".equals(a) || "UNSURE".equals(a)) return "UNCERTAIN";
		if ("NOT_APPLICABLE".equals(a)) return "NOT_APPLICABLE";
		if ("YES".equals(a)) {
			String code = question.reference().questionnaireCode();
			if (code.contains("ASD")) return "ASD";
			if (code.contains("ADHD")) return "ADHD";
			return "ASD+ADHD";
		}
		if ("NO".equals(a)) return "NORMAL";
		return "CONTEXT_MEDICAL";
	}

	private boolean matchesLeading(String questionCategory, String leading) {
		if ("ASD".equals(leading)) return "ASD".equals(questionCategory);
		if ("ADHD".equals(leading)) return "ADHD".equals(questionCategory);
		if ("ASD_ADHD".equals(leading)) return "COMBINED".equals(questionCategory);
		return true;
	}

	private String determinePathway(int answered, String leading, double confidence, double margin, int safetyProbed) {
		if (answered < 5) return "INITIAL_TRIAGE";
		if (safetyProbed < MIN_SAFETY_PROBES && answered >= 5) return "SAFETY_AND_RULE_OUT_CHECK";
		if (confidence < SWITCH_CONFIDENCE_THRESHOLD || margin < SWITCH_MARGIN_THRESHOLD) {
			return "DIFFERENTIAL_CROSS_CHECK";
		}
		return switch (leading) {
			case "ASD" -> "ASD_FOCUSED_FOLLOWUP";
			case "ADHD" -> "ADHD_FOCUSED_FOLLOWUP";
			case "ASD_ADHD" -> "COMORBID_ASD_ADHD_FOLLOWUP";
			default -> "LOW_RISK_CONFIRMATION";
		};
	}

	private String buildSelectionReason(AdaptiveBeliefState belief, PolicyQuestion selected) {
		AdaptiveMetadata meta = selected.adaptiveMetadata();
		if (meta != null && meta.redFlag()) {
			return "ADAPTIVE_SAFETY_RED_FLAG_CHECK";
		}
		if (meta != null && meta.differential()) {
			return "ADAPTIVE_DIFFERENTIAL_CLARIFICATION";
		}
		return "ADAPTIVE_" + belief.activePathway();
	}

	private double shannonEntropy(double[] probs) {
		double h = 0.0;
		for (double p : probs) {
			if (p > 1e-12) {
				h -= p * (Math.log(p) / Math.log(2.0));
			}
		}
		return h;
	}

	private void normalize(double[] p) {
		double sum = 0.0;
		for (double v : p) sum += v;
		if (sum <= 1e-12) {
			for (int i = 0; i < p.length; i++) p[i] = 0.25;
			return;
		}
		for (int i = 0; i < p.length; i++) p[i] /= sum;
	}

	private double round4(double v) {
		return Math.round(v * 10000.0) / 10000.0;
	}

	private record TriggerScore(String questionId, double score) {}
}
