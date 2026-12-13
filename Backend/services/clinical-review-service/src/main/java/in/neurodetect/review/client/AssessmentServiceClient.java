package in.neurodetect.review.client;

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
public class AssessmentServiceClient {

	private static final Logger log = LoggerFactory.getLogger(AssessmentServiceClient.class);

	private final RestClient restClient;

	public AssessmentServiceClient(
			@Value("${neurodetect.services.assessment-url:http://127.0.0.1:8082}") String baseUrl) {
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

	public record AssessmentView(
			UUID id,
			UUID participantReference,
			String respondentType,
			String status,
			Integer ageMonths,
			String district,
			Instant submittedAt) {}

	public AssessmentView getAssessment(UUID assessmentId) {
		try {
			return restClient.get()
					.uri("/api/v1/assessments/{assessmentId}", assessmentId)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(AssessmentView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch assessment {}: {}", assessmentId, ex.getMessage());
			return null;
		}
	}
}
