package in.neurodetect.review.client;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Non-blocking internal client forwarding Doctor Verify/Override verdicts and
 * Before/After PDF references to ai-model-service for Admin fine-tuning curation.
 */
@Component
public class AiModelFeedbackClient {

	private static final Logger log = LoggerFactory.getLogger(AiModelFeedbackClient.class);

	private final RestClient restClient;
	private final String serviceKey;
	private final boolean enabled;

	public AiModelFeedbackClient(
			@Value("${ai-model.base-url:http://127.0.0.1:8090}") String baseUrl,
			@Value("${ai-model.service-key:ai-model-internal-secret-2026}") String serviceKey,
			@Value("${ai-model.feedback-enabled:true}") boolean enabled) {
		this.restClient = RestClient.builder().baseUrl(baseUrl).build();
		this.serviceKey = serviceKey;
		this.enabled = enabled;
	}

	public void sendDoctorFeedback(
			UUID assessmentId,
			UUID caseId,
			Integer childAgeMonths,
			String language,
			String aiPredictedCategory,
			Double aiConfidence,
			String doctorVerdict,
			String doctorVerifiedCategory,
			String doctorNotes,
			List<String> topTriggerQuestionIds,
			List<String> redFlagQuestionIds,
			String beforePdfRef,
			String afterPdfRef,
			boolean trainingConsentGranted) {
		if (!enabled) {
			return;
		}
		try {
			Map<String, Object> payload = new java.util.LinkedHashMap<>();
			payload.put("assessmentId", assessmentId);
			payload.put("caseId", caseId);
			payload.put("childAgeMonths", childAgeMonths);
			payload.put("language", language != null ? language : "en");
			payload.put("aiPredictedCategory", aiPredictedCategory != null ? aiPredictedCategory : "INCONCLUSIVE");
			payload.put("aiConfidence", aiConfidence);
			payload.put("doctorVerdict", doctorVerdict != null ? doctorVerdict : "CORRECT");
			payload.put("doctorVerifiedCategory", doctorVerifiedCategory != null ? doctorVerifiedCategory : (aiPredictedCategory != null ? aiPredictedCategory : "INCONCLUSIVE"));
			payload.put("doctorNotes", doctorNotes);
			payload.put("topTriggerQuestionIds", topTriggerQuestionIds != null ? topTriggerQuestionIds : List.of());
			payload.put("redFlagQuestionIds", redFlagQuestionIds != null ? redFlagQuestionIds : List.of());
			payload.put("beforePdfRef", beforePdfRef);
			payload.put("afterPdfRef", afterPdfRef);
			payload.put("trainingConsentGranted", trainingConsentGranted);

			restClient.post()
					.uri("/api/v1/internal/ai-models/doctor-feedback")
					.header("X-NeuroDetect-Service-Key", serviceKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(payload)
					.retrieve()
					.toBodilessEntity();
		} catch (Exception ex) {
			log.warn("Non-blocking AI feedback delivery failed for assessment {}: {}", assessmentId, ex.getMessage());
		}
	}
}
