package in.neurodetect.review.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ReportServiceClient {

	private static final Logger log = LoggerFactory.getLogger(ReportServiceClient.class);

	private final RestClient restClient;

	public ReportServiceClient(
			@Value("${neurodetect.services.report-url:http://127.0.0.1:8086}") String baseUrl) {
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

	public void triggerReviewedReportGeneration(String bearerToken, UUID caseId, UUID assessmentId) {
		try {
			restClient.post()
					.uri("/api/v1/reports")
					.header("Authorization", "Bearer " + bearerToken)
					.contentType(MediaType.APPLICATION_JSON)
					.body(Map.of(
							"caseId", caseId,
							"assessmentId", assessmentId,
							"reportType", "CLINICIAN_REVIEWED_REPORT"
					))
					.retrieve()
					.toBodilessEntity();
			log.info("Triggered reviewed report generation for case {}", caseId);
		} catch (Exception ex) {
			log.warn("Could not trigger reviewed report generation for case {}: {}", caseId, ex.getMessage());
		}
	}
}
