package in.neurodetect.assessment.routing;

import java.util.List;
import java.util.Map;
import java.util.Set;

import in.neurodetect.assessment.assessment.PresentingConcern;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("(local | test | integration) & !production")
public class SyntheticRoutingPolicyProvider implements RoutingPolicyProvider {

	public static final String POLICY_ID = "DEV-SYNTHETIC-ADAPTIVE";
	public static final int POLICY_VERSION = 1;

	private static final String COMMON_CODE = "DEV_COMMON_FIXTURE";
	private static final String ASD_CODE = "DEV_ASD_FIXTURE";
	private static final String ADHD_CODE = "DEV_ADHD_FIXTURE";
	private static final String COMBINED_CODE = "DEV_COMBINED_FIXTURE";

	private static final Set<String> YES_NO = Set.of("YES", "NO");
	private static final ResponseSchema BINARY_SCHEMA = new ResponseSchema(
			"SINGLE_CHOICE",
			YES_NO,
			false);
	private static final ResponseSchema BINARY_OR_NOT_APPLICABLE_SCHEMA = new ResponseSchema(
			"SINGLE_CHOICE",
			YES_NO,
			true);

	private static final Set<PresentingConcern> ASD_CONCERNS = Set.of(
			PresentingConcern.SOCIAL_COMMUNICATION,
			PresentingConcern.PEER_INTERACTION,
			PresentingConcern.ROUTINES_REPETITIVE_BEHAVIOUR,
			PresentingConcern.SENSORY_BEHAVIOUR,
			PresentingConcern.MULTIPLE_CONCERNS,
			PresentingConcern.NOT_SURE);

	private static final Set<PresentingConcern> ADHD_CONCERNS = Set.of(
			PresentingConcern.ATTENTION_CONCENTRATION,
			PresentingConcern.HYPERACTIVITY_IMPULSIVITY,
			PresentingConcern.MULTIPLE_CONCERNS,
			PresentingConcern.NOT_SURE);

	private final RoutingPolicy policy = new RoutingPolicy(
			POLICY_ID,
			POLICY_VERSION,
			PolicyStatus.SYNTHETIC_TEST_ONLY,
			List.of(
					question(
							"DEV-COMMON-001", COMMON_CODE, DomainCode.DEVELOPMENTAL_HISTORY, 10,
							true, false, null, null, Set.of(), Map.of(), "SYNTHETIC_CORE_CONTEXT_REQUIRED"),
					question(
							"DEV-COMMON-002", COMMON_CODE, DomainCode.FUNCTIONAL_IMPAIRMENT, 20,
							true, false, null, null, Set.of(), Map.of(), "SYNTHETIC_CORE_IMPACT_REQUIRED"),
					question(
							"DEV-SAFETY-001", COMMON_CODE, DomainCode.SAFETY_REVIEW, 30,
							true, false, null, null, Set.of(), Map.of(), "SYNTHETIC_SAFETY_FIXTURE_REQUIRED"),
					question(
							"DEV-ASD-001", ASD_CODE, DomainCode.SOCIAL_COMMUNICATION, 100,
							false, true, null, null, ASD_CONCERNS, Map.of(), "SYNTHETIC_ASD_PRIORITY_FROM_INTAKE"),
					question(
							"DEV-ADHD-001", ADHD_CODE, DomainCode.INATTENTION, 110,
							false, true, null, null, ADHD_CONCERNS, Map.of(), "SYNTHETIC_ADHD_PRIORITY_FROM_INTAKE"),
					question(
							"DEV-AGE-001", COMMON_CODE, DomainCode.DEVELOPMENTAL_HISTORY, 120,
							false, true, 72, 216, Set.of(), Map.of(), "SYNTHETIC_AGE_ELIGIBILITY"),
					question(
							"DEV-ASD-002", ASD_CODE, DomainCode.REPETITIVE_BEHAVIOUR, 200,
							false, true, null, null, Set.of(), Map.of("DEV-ASD-001", "YES"),
							"SYNTHETIC_ASD_FOLLOWUP_REQUIRED"),
					question(
							"DEV-ADHD-002", ADHD_CODE, DomainCode.HYPERACTIVITY, 210,
							false, true, null, null, Set.of(), Map.of("DEV-ADHD-001", "YES"),
							"SYNTHETIC_ADHD_FOLLOWUP_REQUIRED"),
					question(
							"DEV-COMBINED-001", COMBINED_CODE, DomainCode.COMBINED_CONTEXT, 220,
							false, true, null, null, Set.of(),
							Map.of("DEV-ASD-001", "YES", "DEV-ADHD-001", "YES"),
							"SYNTHETIC_COMBINED_FOLLOWUP_REQUIRED")),
			"DEV-SAFETY-001");

	@Override
	public RoutingPolicy currentPolicy() {
		return policy;
	}

	@Override
	public RoutingPolicy getPolicy(String policyId, int version) {
		if (!POLICY_ID.equals(policyId) || POLICY_VERSION != version) {
			throw new RoutingPolicyUnavailableException("The pinned routing policy is unavailable");
		}
		return policy;
	}

	private static PolicyQuestion question(
			String questionId,
			String questionnaireCode,
			DomainCode domain,
			int priority,
			boolean core,
			boolean skippable,
			Integer minimumAge,
			Integer maximumAge,
			Set<PresentingConcern> concerns,
			Map<String, String> prerequisites,
			String explanationCode) {
		return new PolicyQuestion(
				new QuestionReference(questionId, questionnaireCode, 1),
				domain,
				priority,
				core,
				skippable,
				minimumAge,
				maximumAge,
				concerns,
				prerequisites,
				"DEV-AGE-001".equals(questionId) ? BINARY_OR_NOT_APPLICABLE_SCHEMA : BINARY_SCHEMA,
				explanationCode);
	}
}
