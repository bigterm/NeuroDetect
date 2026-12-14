package in.neurodetect.assessment.ai;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import in.neurodetect.assessment.routing.AdaptiveBeliefState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Calls ai-model-service (/api/v1/internal/ai-models/predict) when an assessment is submitted
 * so the live serving Qwen model produces a non-diagnostic screening prediction
 * (ASD, ADHD, ASD_ADHD, or NORMAL) plus 0-10 category ratings.
 * Gracefully falls back to the calibrated Bayesian CAT posterior if ai-model-service is unreachable.
 */
@Component
public class AiModelPredictionClient {

	private static final Logger log = LoggerFactory.getLogger(AiModelPredictionClient.class);

	private final RestClient restClient;
	private final String serviceKey;
	private final boolean enabled;

	public AiModelPredictionClient(
			@Value("${neurodetect.ai-model.base-url:http://127.0.0.1:8090}") String baseUrl,
			@Value("${neurodetect.ai-model.service-key:ai-model-internal-secret-2026}") String serviceKey,
			@Value("${neurodetect.ai-model.enabled:true}") boolean enabled) {
		SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
		rf.setConnectTimeout(Duration.ofSeconds(3));
		rf.setReadTimeout(Duration.ofSeconds(60));
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(rf)
				.build();
		this.serviceKey = serviceKey;
		this.enabled = enabled;
	}

	public AiPredictionResult predict(
			UUID assessmentId,
			Integer childAgeMonths,
			String language,
			String answersSummary,
			AdaptiveBeliefState belief) {
		double asdRating = toScale10(belief.asdProbability());
		double adhdRating = toScale10(belief.adhdProbability());
		double asdAdhdRating = toScale10(belief.asdAdhdProbability());
		double normalRating = toScale10(belief.healthyProbability());

		String fallbackCategory = normalizeCategory(belief.leadingCategory());
		double fallbackConfidence = round2(belief.confidence());

		if (!enabled) {
			return new AiPredictionResult(
					"bayesian-cat-v2",
					fallbackCategory,
					fallbackConfidence,
					asdRating,
					adhdRating,
					asdAdhdRating,
					normalRating,
					"Derived from calibrated Bayesian adaptive screening responses.",
					false);
		}

		try {
			PredictRequest req = new PredictRequest(
					assessmentId,
					childAgeMonths,
					language == null || language.isBlank() ? "en" : language,
					answersSummary,
					belief.asdProbability(),
					belief.adhdProbability(),
					belief.asdAdhdProbability(),
					belief.healthyProbability());

			PredictResponse resp = restClient.post()
					.uri("/api/v1/internal/ai-models/predict")
					.header("X-NeuroDetect-Service-Key", serviceKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(req)
					.retrieve()
					.body(PredictResponse.class);

			if (resp != null && resp.predictedCategory() != null && !resp.predictedCategory().isBlank()) {
				return new AiPredictionResult(
						resp.servedByModelTag() != null ? resp.servedByModelTag() : "qwen3:4b",
						normalizeCategory(resp.predictedCategory()),
						round2(resp.confidence()),
						asdRating,
						adhdRating,
						asdAdhdRating,
						normalRating,
						resp.rationale(),
						resp.usedOllama());
			}
		} catch (Exception ex) {
			log.warn("ai-model-service /predict unavailable for assessment {} ({}); falling back to Bayesian CAT.",
					assessmentId, ex.getMessage());
		}

		return new AiPredictionResult(
				"bayesian-cat-fallback",
				fallbackCategory,
				fallbackConfidence,
				asdRating,
				adhdRating,
				asdAdhdRating,
				normalRating,
				"Derived from calibrated Bayesian adaptive screening responses (local LLM unavailable).",
				false);
	}

	public void recordDoctorFeedback(
			UUID assessmentId,
			Integer childAgeMonths,
			String aiPredictedCategory,
			Double aiConfidence,
			String doctorVerdict,
			String doctorVerifiedCategory,
			String doctorNotes) {
		if (!enabled) return;
		try {
			java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
			body.put("assessmentId", assessmentId);
			body.put("caseId", assessmentId);
			body.put("childAgeMonths", childAgeMonths);
			body.put("language", "en");
			body.put("aiPredictedCategory", normalizeCategory(aiPredictedCategory));
			body.put("aiConfidence", aiConfidence != null ? aiConfidence : 0.5);
			body.put("doctorVerdict", "OVERRIDE".equalsIgnoreCase(doctorVerdict) ? "OVERRIDE" : "CORRECT");
			body.put("doctorVerifiedCategory", normalizeCategory(doctorVerifiedCategory));
			body.put("doctorNotes", doctorNotes != null ? doctorNotes : "");
			body.put("topTriggerQuestionIds", List.of());
			body.put("redFlagQuestionIds", List.of());
			body.put("trainingConsentGranted", true);

			restClient.post()
					.uri("/api/v1/internal/ai-models/doctor-feedback")
					.header("X-NeuroDetect-Service-Key", serviceKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.toBodilessEntity();
		} catch (Exception ex) {
			log.warn("Could not forward doctor feedback for assessment {} to ai-model-service: {}",
					assessmentId, ex.getMessage());
		}
	}

	public static double toScale10(double probability) {
		double clamped = Math.max(0.0, Math.min(1.0, probability));
		return Math.round(clamped * 100.0) / 10.0;
	}

	private static double round2(double value) {
		return Math.round(Math.max(0.0, Math.min(1.0, value)) * 100.0) / 100.0;
	}

	private static String normalizeCategory(String raw) {
		if (raw == null) return "NORMAL";
		String upper = raw.trim().toUpperCase().replace("+", "_").replace(" ", "_");
		return switch (upper) {
			case "ASD" -> "ASD";
			case "ADHD" -> "ADHD";
			case "ASD_ADHD", "BOTH", "COMBINED" -> "ASD_ADHD";
			default -> "NORMAL";
		};
	}

	public record PredictRequest(
			UUID assessmentId,
			Integer childAgeMonths,
			String language,
			String answersSummary,
			Double catAsdProb,
			Double catAdhdProb,
			Double catBothProb,
			Double catHealthyProb) {}

	public record PredictResponse(
			String servedByModelTag,
			String predictedCategory,
			double confidence,
			String rationale,
			boolean usedOllama,
			String disclaimer) {}

	public record AiPredictionResult(
			String servedByModelTag,
			String predictedCategory,
			double confidence,
			double asdRating,
			double adhdRating,
			double asdAdhdRating,
			double normalRating,
			String rationale,
			boolean usedOllama) {}
}
