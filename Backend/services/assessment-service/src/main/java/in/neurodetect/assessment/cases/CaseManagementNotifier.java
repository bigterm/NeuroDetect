package in.neurodetect.assessment.cases;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;

@Component
public class CaseManagementNotifier {

	private record CaseRegistrationResponse(UUID id, String caseReference) {}

	private static final Logger log = LoggerFactory.getLogger(CaseManagementNotifier.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient restClient;
	private final RestClient identityClient;
	private final String serviceKey;
	private final String identityServiceKey;
	private final boolean enabled;

	public CaseManagementNotifier(
			@Value("${case-management.base-url:http://127.0.0.1:8085}") String baseUrl,
			@Value("${case-management.service-key:case-service-internal-secret-2026}") String serviceKey,
			@Value("${neurodetect.services.identity-url:http://127.0.0.1:8084}") String identityUrl,
			@Value("${neurodetect.internal.assessment-service-key:}") String identityServiceKey,
			@Value("${case-management.enabled:true}") boolean enabled) {
		this.enabled = enabled;
		this.serviceKey = serviceKey;
		this.identityServiceKey = identityServiceKey;
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(2))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(3));
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
		this.identityClient = RestClient.builder()
				.baseUrl(identityUrl)
				.requestFactory(requestFactory)
				.build();
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onAssessmentSubmitted(AssessmentSubmittedEvent event) {
		if (!enabled) {
			return;
		}
		try {
			UUID childRef = event.participantReference() != null ? event.participantReference() : UUID.randomUUID();
			Authentication auth = SecurityContextHolder.getContext().getAuthentication();
			String caregiverRef = (auth != null && auth.getName() != null && !auth.getName().isBlank())
					? auth.getName()
					: "caregiver-" + childRef;
			java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
			body.put("assessmentId", event.assessmentId());
			body.put("submissionReference", event.submissionReference());
			body.put("childReference", childRef);
			body.put("caregiverReference", caregiverRef);
			body.put("submittedAt", event.submittedAt().toString());
			if (event.aiPredictedCategory() != null) body.put("aiPredictedCategory", event.aiPredictedCategory());
			if (event.aiConfidence() != null) body.put("aiConfidence", event.aiConfidence());
			if (event.asdRating() != null) body.put("asdRating", event.asdRating());
			if (event.adhdRating() != null) body.put("adhdRating", event.adhdRating());
			if (event.asdAdhdRating() != null) body.put("asdAdhdRating", event.asdAdhdRating());
			if (event.normalRating() != null) body.put("normalRating", event.normalRating());

			CaseRegistrationResponse caseRecord = null;
			for (int attempt = 1; attempt <= 3; attempt++) {
				try {
					caseRecord = restClient.post()
							.uri("/api/v1/cases/internal")
							.header(SERVICE_KEY_HEADER, serviceKey)
							.contentType(MediaType.APPLICATION_JSON)
							.body(body)
							.retrieve()
							.body(CaseRegistrationResponse.class);
					if (caseRecord != null) break;
				} catch (Exception ex) {
					if (attempt == 3) throw ex;
					try { Thread.sleep(300L * attempt); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
				}
			}
			if (caseRecord == null) {
				throw new IllegalStateException("Case management service returned an empty case record.");
			}

			for (int attempt = 1; attempt <= 3; attempt++) {
				try {
					identityClient.post()
							.uri("/api/v1/internal/assessments/submitted")
							.header(SERVICE_KEY_HEADER, identityServiceKey)
							.contentType(MediaType.APPLICATION_JSON)
							.body(Map.of(
									"assessmentId", event.assessmentId(),
									"caseId", caseRecord.id(),
									"caseReference", caseRecord.caseReference()))
							.retrieve()
							.toBodilessEntity();
					break;
				} catch (Exception ex) {
					if (attempt == 3) {
						log.warn("Identity assessment completion sync failed after 3 attempts for {}: {}",
								event.assessmentId(), ex.getMessage());
					} else {
						try { Thread.sleep(300L * attempt); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
					}
				}
			}
			log.info("Registered case {} and completion status for assessment {}",
					caseRecord.id(), event.assessmentId());
		}
		catch (Exception ex) {
			log.warn("Case management service notification failed for assessment {} (will be reconciled): {}",
					event.assessmentId(), ex.getMessage());
		}
	}
}
