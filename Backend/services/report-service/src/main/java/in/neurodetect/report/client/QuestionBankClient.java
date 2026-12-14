package in.neurodetect.report.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class QuestionBankClient {

	private static final Logger log = LoggerFactory.getLogger(QuestionBankClient.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient restClient;
	private final String serviceKey;

	public QuestionBankClient(
			@Value("${neurodetect.services.question-bank-url:http://127.0.0.1:8081}") String baseUrl,
			@Value("${neurodetect.services.question-bank-service-key:${QUESTION_BANK_SERVICE_KEY:question-bank-internal-secret-2026}}") String serviceKey) {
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

	public record QuestionOptionView(String code, String label) {}
	public record VersionedQuestionView(
			String questionnaireCode,
			int version,
			String language,
			String questionId,
			int sourceQuestionNumber,
			String text,
			String responseFormat,
			List<QuestionOptionView> options) {}

	public VersionedQuestionView getQuestion(String code, int version, String questionId, String language) {
		try {
			return restClient.get()
					.uri("/api/v1/service/questionnaires/{code}/versions/{version}/questions/{questionId}?language={language}",
							code, version, questionId, language != null ? language : "en")
					.header(SERVICE_KEY_HEADER, serviceKey)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(VersionedQuestionView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch versioned question {} ({}:v{}) in language {}: {}",
					questionId, code, version, language, ex.getMessage());
			return null;
		}
	}
}
