package in.neurodetect.assessment.routing;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.questionbank.AdaptivePoolQuestion;
import in.neurodetect.assessment.questionbank.PublishedQuestion;
import in.neurodetect.assessment.questionbank.InvalidQuestionContentException;
import in.neurodetect.assessment.questionbank.PublishedQuestionnaire;
import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.QuestionBankUnavailableException;
import in.neurodetect.assessment.questionbank.QuestionContent;
import in.neurodetect.assessment.questionbank.QuestionOption;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Builds the caregiver workflow from approved, published Question Bank content.
 * The policy pins a short screening sequence rather than exposing the legacy
 * synthetic development fixture or asking an entire long-form instrument.
 */
@Component
@Profile("local | production | (!local & !test & !integration)")
public class QuestionBankRoutingPolicyProvider implements RoutingPolicyProvider {

	public static final String DEFAULT_QUESTIONNAIRE = "CASST_COMBINED_PARENT";
	private static final String POLICY_PREFIX = "CAREGIVER-SCREENING-";
	private static final int SCREENING_QUESTION_COUNT = 15;
	private static final Set<String> SUPPORTED_QUESTIONNAIRES = Set.of(
			"CASST_ASD_PARENT",
			"CASST_ADHD_PARENT",
			"CASST_COMBINED_PARENT");

	private final QuestionBankGateway questionBankGateway;
	private final Map<String, RoutingPolicy> policies = new ConcurrentHashMap<>();

	public QuestionBankRoutingPolicyProvider(QuestionBankGateway questionBankGateway) {
		this.questionBankGateway = questionBankGateway;
	}

	@Override
	public RoutingPolicy currentPolicy() {
		return currentPolicy(DEFAULT_QUESTIONNAIRE);
	}

	@Override
	public RoutingPolicy currentPolicy(String requestedQuestionnaireCode) {
		String questionnaireCode = normalizeQuestionnaireCode(requestedQuestionnaireCode);
		int publishedVersion;
		try {
			publishedVersion = questionBankGateway.listPublishedQuestionnaires().stream()
					.filter(item -> questionnaireCode.equals(item.code()))
					.mapToInt(PublishedQuestionnaire::publishedVersion)
					.findFirst()
					.orElseThrow(() -> new RoutingPolicyUnavailableException(
							"The selected questionnaire does not have a published version"));
		} catch (InvalidQuestionContentException | QuestionBankUnavailableException ex) {
			throw new RoutingPolicyUnavailableException("Routing policy unavailable from Question Bank: " + ex.getMessage());
		}
		return policy(questionnaireCode, publishedVersion);
	}

	@Override
	public RoutingPolicy getPolicy(String policyId, int version) {
		if (policyId == null || !policyId.startsWith(POLICY_PREFIX)) {
			throw new RoutingPolicyUnavailableException("The pinned routing policy is unavailable");
		}
		String questionnaireCode = policyId.substring(POLICY_PREFIX.length());
		if (!SUPPORTED_QUESTIONNAIRES.contains(questionnaireCode) || version < 1) {
			throw new RoutingPolicyUnavailableException("The pinned routing policy is unavailable");
		}
		return policy(questionnaireCode, version);
	}

	private RoutingPolicy policy(String questionnaireCode, int questionnaireVersion) {
		String policyId = POLICY_PREFIX + questionnaireCode;
		String cacheKey = policyId + ":" + questionnaireVersion;
		return policies.computeIfAbsent(cacheKey, ignored -> new RoutingPolicy(
				policyId,
				questionnaireVersion,
				PolicyStatus.APPROVED,
				buildQuestions(questionnaireCode, questionnaireVersion),
				null));
	}

	private List<PolicyQuestion> buildQuestions(String questionnaireCode, int questionnaireVersion) {
		// Use the full 733-question v2 adaptive pool when available on the live Question Bank
		List<AdaptivePoolQuestion> adaptivePool = questionBankGateway.listAdaptivePool("en", null);
		if (adaptivePool != null && !adaptivePool.isEmpty()) {
			List<AdaptivePoolQuestion> matching = adaptivePool.stream()
					.filter(q -> q.version() == questionnaireVersion
							|| ("CASST_COMBINED_PARENT".equals(questionnaireCode) && q.version() >= 2))
					.filter(q -> "CASST_COMBINED_PARENT".equals(questionnaireCode)
							|| questionnaireCode.equals(q.questionnaireCode())
							|| q.differential())
					.toList();
			if (!matching.isEmpty()) {
				return matching.stream()
						.map(this::buildAdaptiveQuestion)
						.toList();
			}
		}

		List<PublishedQuestion> publishedQuestions = questionBankGateway.listPublishedQuestions(
				questionnaireCode, questionnaireVersion, SCREENING_QUESTION_COUNT);
		if (publishedQuestions.isEmpty()) {
			throw new RoutingPolicyUnavailableException(
					"The selected published questionnaire has no approved questions");
		}
		return publishedQuestions.stream()
				.sorted(java.util.Comparator.comparingInt(PublishedQuestion::displayOrder))
				.map(question -> buildQuestion(questionnaireCode, questionnaireVersion, question))
				.toList();
	}

	private PolicyQuestion buildAdaptiveQuestion(AdaptivePoolQuestion item) {
		QuestionReference reference = new QuestionReference(
				item.questionId(), item.questionnaireCode(), item.version());
		Set<String> optionCodes = item.options().stream()
				.map(AdaptivePoolQuestion.AdaptivePoolOption::code)
				.map(code -> code.toUpperCase(Locale.ROOT))
				.collect(java.util.stream.Collectors.toUnmodifiableSet());
		Map<String, String> optionSignals = item.options().stream()
				.collect(java.util.stream.Collectors.toUnmodifiableMap(
						o -> o.code().toUpperCase(Locale.ROOT),
						AdaptivePoolQuestion.AdaptivePoolOption::signalCategory,
						(a, b) -> a));
		DomainCode domain = domainFor(item.primaryDomain(), item.questionnaireCode());
		AdaptiveMetadata meta = new AdaptiveMetadata(
				item.category(),
				item.primaryDomain(),
				item.differential(),
				item.redFlag(),
				item.medicalRuleOut(),
				item.settingContext(),
				item.informationWeight(),
				optionSignals);
		return new PolicyQuestion(
				reference,
				domain,
				item.displayOrder(),
				item.differential() || item.redFlag(),
				false,
				item.minAgeMonths(),
				item.maxAgeMonths(),
				concernsFor(domain),
				Map.of(),
				new ResponseSchema(
						item.responseFormat() != null ? item.responseFormat() : "SINGLE_CHOICE",
						optionCodes.isEmpty() ? Set.of("YES", "NO", "NOT_SURE", "NOT_APPLICABLE") : optionCodes,
						false),
				"NEURODETECT_V2_ADAPTIVE_CAT",
				meta);
	}

	private PolicyQuestion buildQuestion(
			String questionnaireCode,
			int questionnaireVersion,
			PublishedQuestion publishedQuestion) {
		QuestionReference reference = new QuestionReference(
				publishedQuestion.questionId(), questionnaireCode, questionnaireVersion);
		QuestionContent content = questionBankGateway.getQuestion(reference, "en");
		Set<String> optionCodes = content.options().stream()
				.map(QuestionOption::code)
				.map(code -> code.toUpperCase(Locale.ROOT))
				.collect(java.util.stream.Collectors.toUnmodifiableSet());
		if (optionCodes.isEmpty()) {
			throw new RoutingPolicyUnavailableException(
					"The selected screening question has no approved response options");
		}
		DomainCode domain = domainFor(publishedQuestion.primaryDomain(), questionnaireCode);
		boolean requiredCore = !"CASST_COMBINED_PARENT".equals(questionnaireCode)
				|| isUniversalDomain(domain);
		return new PolicyQuestion(
				reference,
				domain,
				publishedQuestion.displayOrder(),
				requiredCore,
				!requiredCore,
				null,
				null,
				concernsFor(domain),
				Map.of(),
				new ResponseSchema(content.responseFormat(), optionCodes, false),
				"ADMIN_PUBLISHED_SCREENING_SEQUENCE");
	}

	private String normalizeQuestionnaireCode(String requestedQuestionnaireCode) {
		String questionnaireCode = requestedQuestionnaireCode == null || requestedQuestionnaireCode.isBlank()
				? DEFAULT_QUESTIONNAIRE
				: requestedQuestionnaireCode.trim().toUpperCase(Locale.ROOT);
		if (!SUPPORTED_QUESTIONNAIRES.contains(questionnaireCode)) {
			throw new RoutingPolicyUnavailableException("The selected questionnaire is not supported");
		}
		return questionnaireCode;
	}

	private DomainCode domainFor(String primaryDomain, String questionnaireCode) {
		if (primaryDomain == null || primaryDomain.isBlank()) {
			return defaultDomain(questionnaireCode);
		}
		String domain = primaryDomain.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
		if (domain.contains("SOCIAL")
				|| domain.contains("COMMUNICATION")
				|| domain.contains("INTERACTION")
				|| domain.contains("SHARED_ATTENTION")
				|| domain.contains("AUTISM_SPECTRUM")) {
			return DomainCode.SOCIAL_COMMUNICATION;
		}
		if (domain.contains("REPETITIVE") || domain.contains("ROUTINE")) {
			return DomainCode.REPETITIVE_BEHAVIOUR;
		}
		if (domain.contains("SENSORY")) {
			return DomainCode.SENSORY_DIFFERENCES;
		}
		if (domain.contains("INATTENTION") || domain.contains("ATTENTION")) {
			return DomainCode.INATTENTION;
		}
		if (domain.contains("HYPERACTIVITY")) {
			return DomainCode.HYPERACTIVITY;
		}
		if (domain.contains("IMPULSIVITY") || domain.contains("IMPULSE")) {
			return DomainCode.IMPULSIVITY;
		}
		if (domain.contains("FUNCTION") || domain.contains("IMPAIRMENT")) {
			return DomainCode.FUNCTIONAL_IMPAIRMENT;
		}
		if (domain.contains("DEVELOPMENT") || domain.contains("HISTORY")) {
			return DomainCode.DEVELOPMENTAL_HISTORY;
		}
		if (domain.contains("SAFETY")) {
			return DomainCode.SAFETY_REVIEW;
		}
		return defaultDomain(questionnaireCode);
	}

	private DomainCode defaultDomain(String questionnaireCode) {
		return switch (questionnaireCode) {
			case "CASST_ASD_PARENT" -> DomainCode.SOCIAL_COMMUNICATION;
			case "CASST_ADHD_PARENT" -> DomainCode.INATTENTION;
			default -> DomainCode.COMBINED_CONTEXT;
		};
	}

	private Set<PresentingConcern> concernsFor(DomainCode domain) {
		Set<PresentingConcern> general = Set.of(
				PresentingConcern.MULTIPLE_CONCERNS,
				PresentingConcern.NOT_SURE);
		return switch (domain) {
			case SOCIAL_COMMUNICATION -> union(general,
					PresentingConcern.SOCIAL_COMMUNICATION,
					PresentingConcern.PEER_INTERACTION);
			case REPETITIVE_BEHAVIOUR -> union(general,
					PresentingConcern.ROUTINES_REPETITIVE_BEHAVIOUR);
			case SENSORY_DIFFERENCES -> union(general,
					PresentingConcern.SENSORY_BEHAVIOUR);
			case INATTENTION -> union(general,
					PresentingConcern.ATTENTION_CONCENTRATION);
			case HYPERACTIVITY, IMPULSIVITY -> union(general,
					PresentingConcern.HYPERACTIVITY_IMPULSIVITY);
			case FUNCTIONAL_IMPAIRMENT, DEVELOPMENTAL_HISTORY, SAFETY_REVIEW -> general;
			case COMBINED_CONTEXT -> Set.of(PresentingConcern.values());
		};
	}

	private boolean isUniversalDomain(DomainCode domain) {
		return domain == DomainCode.FUNCTIONAL_IMPAIRMENT
				|| domain == DomainCode.DEVELOPMENTAL_HISTORY
				|| domain == DomainCode.SAFETY_REVIEW
				|| domain == DomainCode.COMBINED_CONTEXT;
	}

	private Set<PresentingConcern> union(
			Set<PresentingConcern> base,
			PresentingConcern... concerns) {
		java.util.EnumSet<PresentingConcern> result = java.util.EnumSet.copyOf(base);
		java.util.Collections.addAll(result, concerns);
		return Set.copyOf(result);
	}
}
