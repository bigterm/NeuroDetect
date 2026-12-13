package in.neurodetect.cases.client;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AssessmentServiceClient {

	private static final Logger log = LoggerFactory.getLogger(AssessmentServiceClient.class);
	private final RestClient restClient;

	public AssessmentServiceClient(
			@Value("${neurodetect.services.assessment-url:http://127.0.0.1:8082}") String assessmentUrl) {
		this.restClient = RestClient.builder().baseUrl(assessmentUrl).build();
	}

	public record AssessmentSummary(
			UUID id,
			String status,
			String submittedAt,
			UUID participantReference
	) {}

	public AssessmentSummary verifySubmittedAssessment(UUID assessmentId, String bearerToken) {
		try {
			RestClient.RequestHeadersSpec<?> req = restClient.get()
					.uri("/api/v1/assessments/{id}", assessmentId)
					.accept(MediaType.APPLICATION_JSON);
			if (bearerToken != null && !bearerToken.isBlank()) {
				req.header("Authorization", "Bearer " + bearerToken);
			}
			return req.retrieve().body(AssessmentSummary.class);
		} catch (Exception ex) {
			log.warn("Could not verify assessment {} with assessment-service: {}", assessmentId, ex.getMessage());
			return null;
		}
	}
}
