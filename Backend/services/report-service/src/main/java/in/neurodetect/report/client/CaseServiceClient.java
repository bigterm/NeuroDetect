package in.neurodetect.report.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class CaseServiceClient {

	private static final Logger log = LoggerFactory.getLogger(CaseServiceClient.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient restClient;
	private final String serviceKey;

	public CaseServiceClient(
			@Value("${neurodetect.services.case-url:http://127.0.0.1:8085}") String baseUrl,
			@Value("${neurodetect.internal.api-key:case-service-internal-secret-2026}") String serviceKey) {
		this.serviceKey = serviceKey;
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(3))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(5));
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
	}

	public record CaseView(
			UUID id,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			UUID childReference,
			String caregiverReference,
			String status) {}

	public CaseView getCaseById(UUID caseId) {
		try {
			return restClient.get()
					.uri("/api/v1/cases/internal/{id}", caseId)
					.header(SERVICE_KEY_HEADER, serviceKey)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(CaseView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch case {}: {}", caseId, ex.getMessage());
			return null;
		}
	}

	public CaseView getCaseByAssessmentId(UUID assessmentId) {
		try {
			return restClient.get()
					.uri("/api/v1/cases/internal/by-assessment/{assessmentId}", assessmentId)
					.header(SERVICE_KEY_HEADER, serviceKey)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(CaseView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch case for assessment {}: {}", assessmentId, ex.getMessage());
			return null;
		}
	}
}
