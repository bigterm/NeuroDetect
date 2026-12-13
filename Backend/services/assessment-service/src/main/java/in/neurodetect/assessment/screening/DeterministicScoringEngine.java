package in.neurodetect.assessment.screening;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.Assessment;
import in.neurodetect.assessment.assessment.AssessmentResponse;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class DeterministicScoringEngine {

	private final ObjectMapper objectMapper;

	public DeterministicScoringEngine(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public record ScoringCalculationResult(
			String scoringVersion,
			BigDecimal score,
			String interpretation,
			String clinicalSummary,
			String domainScoresJson) {
	}

	public ScoringCalculationResult calculate(Assessment assessment, List<AssessmentResponse> responses) {
		Objects.requireNonNull(assessment, "assessment cannot be null");
		List<AssessmentResponse> activeAnswers = (responses == null ? List.<AssessmentResponse>of() : responses)
				.stream()
				.filter(r -> "ACTIVE".equals(r.getRecordStatus()))
				.toList();

		String code = null;
		if (assessment.getCurrentQuestionReference() != null) {
			code = assessment.getCurrentQuestionReference().questionnaireCode();
		}
		if (code == null && !assessment.getQuestionnaireVersions().isEmpty()) {
			code = assessment.getQuestionnaireVersions().keySet().iterator().next();
		}
		if (code == null && !activeAnswers.isEmpty()) {
			code = activeAnswers.get(0).getQuestionnaireCode();
		}
		String normalizedCode = code == null ? "GENERIC" : code.toUpperCase(Locale.ROOT);

		if (normalizedCode.contains("MCHAT") || normalizedCode.contains("ASD") || normalizedCode.startsWith("DEV_ASD")) {
			return scoreAsdInstrument(normalizedCode, activeAnswers);
		} else if (normalizedCode.contains("ADHD") || normalizedCode.startsWith("DEV_ADHD")) {
			return scoreAdhdInstrument(normalizedCode, activeAnswers);
		} else if (normalizedCode.contains("COMBINED") || normalizedCode.startsWith("DEV_COMBINED")) {
			return scoreCombinedInstrument(normalizedCode, activeAnswers);
		}

		return buildQualitativeSummary(normalizedCode, activeAnswers);
	}

	private ScoringCalculationResult scoreAsdInstrument(String code, List<AssessmentResponse> answers) {
		int totalAnswered = 0;
		int riskCount = 0;
		Map<String, Integer> domainCounts = new HashMap<>();

		for (AssessmentResponse r : answers) {
			if (r.getAnswerStatus() == AnswerStatus.ANSWERED && r.getNormalizedAnswer() != null) {
				totalAnswered++;
				String ans = r.getNormalizedAnswer().toUpperCase(Locale.ROOT).trim();
				// Risk endorsement: in typical screening, affirmative concerns or "NO" to milestones count as risk
				boolean isRisk = ans.equals("YES") || ans.equals("OFTEN") || ans.equals("ALWAYS") || ans.equals("SEVERE");
				if (r.getQuestionId().contains("DEV-ASD") || r.getQuestionId().contains("ASD-") || r.getQuestionId().contains("MCHAT")) {
					if (ans.equals("NO") && (r.getQuestionId().endsWith("-001") || r.getQuestionId().endsWith("-002") || r.getQuestionId().endsWith("-005"))) {
						isRisk = true; // Failure on joint attention/eye contact milestone
					}
				}
				if (isRisk) {
					riskCount++;
				}
				String domain = r.getQuestionId().startsWith("DEV") ? "DEV_DOMAIN" : "SOCIAL_COMMUNICATION";
				domainCounts.put(domain, domainCounts.getOrDefault(domain, 0) + (isRisk ? 1 : 0));
			}
		}

		BigDecimal finalScore = BigDecimal.valueOf(riskCount);
		String interpretation;
		String summary;

		if (riskCount <= 2) {
			interpretation = "LOW_RISK";
			summary = "Low Risk Profile. Score: %d. Typical developmental progress reported across assessed social communication domains. Surveillance recommended at routine checkups."
					.formatted(riskCount);
		} else if (riskCount <= 7) {
			interpretation = "MEDIUM_RISK";
			summary = "Medium Risk Profile. Score: %d. Multiple developmental concerns endorsed. Clinical developmental follow-up interview and evaluation recommended."
					.formatted(riskCount);
		} else {
			interpretation = "HIGH_RISK";
			summary = "High Risk Profile. Score: %d. Significant developmental differences endorsed. Comprehensive specialist clinical evaluation and early intervention consultation strongly indicated."
					.formatted(riskCount);
		}

		Map<String, Object> domainMap = new HashMap<>();
		domainMap.put("totalQuestionsAnswered", totalAnswered);
		domainMap.put("totalRiskEndorsements", riskCount);
		domainMap.put("domainBreakdown", domainCounts);

		return new ScoringCalculationResult(
				"MCHAT_RF_DETERMINISTIC_V1",
				finalScore,
				interpretation,
				summary,
				toJson(domainMap));
	}

	private ScoringCalculationResult scoreAdhdInstrument(String code, List<AssessmentResponse> answers) {
		int totalAnswered = 0;
		int inattentionCount = 0;
		int hyperactivityCount = 0;

		for (AssessmentResponse r : answers) {
			if (r.getAnswerStatus() == AnswerStatus.ANSWERED && r.getNormalizedAnswer() != null) {
				totalAnswered++;
				String ans = r.getNormalizedAnswer().toUpperCase(Locale.ROOT).trim();
				boolean isElevated = ans.equals("YES") || ans.equals("OFTEN") || ans.equals("VERY_OFTEN") || ans.equals("ALWAYS");
				if (isElevated) {
					if (r.getQuestionId().contains("INATTENT") || r.getQuestionId().contains("001")) {
						inattentionCount++;
					} else {
						hyperactivityCount++;
					}
				}
			}
		}

		int totalRisk = inattentionCount + hyperactivityCount;
		BigDecimal finalScore = BigDecimal.valueOf(totalRisk);
		String interpretation;
		String summary;

		if (totalRisk <= 2) {
			interpretation = "LOW_RISK";
			summary = "Low Risk Profile for ADHD indicators. Score: %d. Attention and impulse control reported within age expectations."
					.formatted(totalRisk);
		} else if (totalRisk <= 6) {
			interpretation = "MODERATE_CONCERN";
			summary = "Moderate Concern Profile. Score: %d (Inattention: %d, Hyperactivity: %d). Inattention or activity regulation concerns noted; educational and clinical review recommended."
					.formatted(totalRisk, inattentionCount, hyperactivityCount);
		} else {
			interpretation = "ELEVATED_CONCERN";
			summary = "Elevated Concern Profile. Score: %d (Inattention: %d, Hyperactivity: %d). Pronounced attention regulation or hyperactivity indicators endorsed. Specialist developmental review indicated."
					.formatted(totalRisk, inattentionCount, hyperactivityCount);
		}

		Map<String, Object> domainMap = new HashMap<>();
		domainMap.put("totalQuestionsAnswered", totalAnswered);
		domainMap.put("inattentionScore", inattentionCount);
		domainMap.put("hyperactivityScore", hyperactivityCount);

		return new ScoringCalculationResult(
				"CASST_ADHD_DETERMINISTIC_V1",
				finalScore,
				interpretation,
				summary,
				toJson(domainMap));
	}

	private ScoringCalculationResult scoreCombinedInstrument(String code, List<AssessmentResponse> answers) {
		int totalAnswered = 0;
		int asdFlags = 0;
		int adhdFlags = 0;

		for (AssessmentResponse r : answers) {
			if (r.getAnswerStatus() == AnswerStatus.ANSWERED && r.getNormalizedAnswer() != null) {
				totalAnswered++;
				String ans = r.getNormalizedAnswer().toUpperCase(Locale.ROOT).trim();
				if (ans.equals("YES") || ans.equals("OFTEN") || ans.equals("ALWAYS")) {
					if (r.getQuestionId().contains("ASD")) {
						asdFlags++;
					} else if (r.getQuestionId().contains("ADHD")) {
						adhdFlags++;
					} else {
						asdFlags++;
					}
				}
			}
		}

		int total = asdFlags + adhdFlags;
		BigDecimal finalScore = BigDecimal.valueOf(total);
		String interpretation = total <= 3 ? "LOW_RISK" : (total <= 8 ? "MODERATE_CONCERN" : "ELEVATED_CONCERN");
		String summary = "Combined ASD/ADHD Developmental Screening Summary. Total flags: %d (ASD markers: %d, ADHD markers: %d). Recommended for clinician review."
				.formatted(total, asdFlags, adhdFlags);

		Map<String, Object> domainMap = new HashMap<>();
		domainMap.put("totalQuestionsAnswered", totalAnswered);
		domainMap.put("asdFlags", asdFlags);
		domainMap.put("adhdFlags", adhdFlags);

		return new ScoringCalculationResult(
				"COMBINED_DEVELOPMENTAL_V1",
				finalScore,
				interpretation,
				summary,
				toJson(domainMap));
	}

	private ScoringCalculationResult buildQualitativeSummary(String code, List<AssessmentResponse> answers) {
		long answered = answers.stream().filter(a -> a.getAnswerStatus() == AnswerStatus.ANSWERED).count();
		String summary = "Qualitative caregiver screening responses recorded (%d items completed). Descriptive response history available for clinician evaluation. Autonomous numerical score not configured."
				.formatted(answered);

		Map<String, Object> domainMap = new HashMap<>();
		domainMap.put("totalAnswered", answered);
		domainMap.put("questionnaireCode", code);

		return new ScoringCalculationResult(
				"QUALITATIVE_SUMMARY_V1",
				null,
				"QUALITATIVE_RECORD_COMPLETED",
				summary,
				toJson(domainMap));
	}

	private String toJson(Map<String, Object> map) {
		try {
			return objectMapper.writeValueAsString(map);
		} catch (Exception e) {
			return "{}";
		}
	}
}
