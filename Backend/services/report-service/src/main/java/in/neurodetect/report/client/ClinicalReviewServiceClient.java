package in.neurodetect.report.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ClinicalReviewServiceClient {

	private static final Logger log = LoggerFactory.getLogger(ClinicalReviewServiceClient.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient restClient;
	private final String serviceKey;

	public ClinicalReviewServiceClient(
			@Value("${neurodetect.services.review-url:http://127.0.0.1:8087}") String baseUrl,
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

	public record ClinicalReviewView(
			UUID id,
			UUID caseId,
			UUID assessmentId,
			String doctorReference,
			String reviewStatus,
			Long version,
			Instant createdAt,
			Instant updatedAt,
			Instant approvedAt,
			String approvedBy,
			Instant releasedAt,
			String releasedBy,
			String currentNoteText,
			String doctorVerdict,
			String doctorVerifiedCategory) {
		public ClinicalReviewView(
				UUID id,
				UUID caseId,
				UUID assessmentId,
				String doctorReference,
				String reviewStatus,
				Long version,
				Instant createdAt,
				Instant updatedAt,
				Instant approvedAt,
				String approvedBy,
				Instant releasedAt,
				String releasedBy,
				String currentNoteText) {
			this(id, caseId, assessmentId, doctorReference, reviewStatus, version, createdAt, updatedAt,
					approvedAt, approvedBy, releasedAt, releasedBy, currentNoteText, null, null);
		}
	}

	public ClinicalReviewView getReviewByCase(UUID caseId) {
		try {
			return restClient.get()
					.uri("/api/v1/reviews/internal/case/{caseId}", caseId)
					.header(SERVICE_KEY_HEADER, serviceKey)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(ClinicalReviewView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch clinical review for case {}: {}", caseId, ex.getMessage());
			return null;
		}
	}
}
