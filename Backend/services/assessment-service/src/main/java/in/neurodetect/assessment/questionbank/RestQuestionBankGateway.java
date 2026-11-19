package in.neurodetect.assessment.questionbank;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import in.neurodetect.assessment.routing.QuestionReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
@Profile("production | (!local & !test)")
public class RestQuestionBankGateway implements QuestionBankGateway {

	private final RestClient restClient;

	public RestQuestionBankGateway(
			@Value("${question-bank.base-url}") String baseUrl,
			@Value("${question-bank.connect-timeout}") Duration connectTimeout,
			@Value("${question-bank.read-timeout}") Duration readTimeout) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(connectTimeout)
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
	}

	@Override
	public List<PublishedQuestionnaire> listPublishedQuestionnaires() {
		try {
			QuestionnaireApiResponse[] response = restClient.get()
					.uri("/api/v1/questionnaires")
					.retrieve()
					.body(QuestionnaireApiResponse[].class);
			if (response == null) {
				throw invalid("INVALID_QUESTION_BANK_RESPONSE", "Question Bank returned an empty manifest response");
			}
			return Arrays.stream(response)
					.map(item -> {
						if (item.code() == null || item.publishedVersion() < 1) {
							throw invalid("INVALID_QUESTION_BANK_RESPONSE", "Question Bank returned invalid version metadata");
						}
						return new PublishedQuestionnaire(item.code(), item.publishedVersion());
					})
					.toList();
		}
		catch (ResourceAccessException exception) {
			throw new QuestionBankUnavailableException("Question Bank timed out or could not be reached", exception);
		}
		catch (HttpServerErrorException exception) {
			throw new QuestionBankUnavailableException("Question Bank returned a server error", exception);
		}
	}

	@Override
	public QuestionContent getQuestion(QuestionReference reference, String language) {
		try {
			QuestionApiResponse response = restClient.get()
					.uri(uriBuilder -> uriBuilder
							.path("/api/v1/questions/{questionId}")
							.queryParam("language", language)
							.build(reference.questionId()))
					.retrieve()
					.body(QuestionApiResponse.class);
			validateQuestion(response, reference, language);
			return new QuestionContent(
					reference,
					response.language(),
					response.text(),
					response.responseFormat(),
					List.of(),
					response.clinicalReviewStatus());
		}
		catch (HttpClientErrorException.NotFound exception) {
			throw invalid("QUESTION_NOT_FOUND", "The pinned question is unavailable from Question Bank");
		}
		catch (ResourceAccessException exception) {
			throw new QuestionBankUnavailableException("Question Bank timed out or could not be reached", exception);
		}
		catch (HttpServerErrorException exception) {
			throw new QuestionBankUnavailableException("Question Bank returned a server error", exception);
		}
	}

	private void validateQuestion(
			QuestionApiResponse response,
			QuestionReference expected,
			String expectedLanguage) {
		if (response == null
				|| response.questionId() == null
				|| response.questionnaireCode() == null
				|| response.text() == null
				|| response.text().isBlank()) {
			throw invalid("INVALID_QUESTION_METADATA", "Question Bank returned incomplete question metadata");
		}
		if (!expected.questionId().equals(response.questionId())
				|| !expected.questionnaireCode().equals(response.questionnaireCode())
				|| expected.questionnaireVersion() != response.version()) {
			throw invalid("INCORRECT_QUESTION_VERSION", "Question Bank returned a different question version");
		}
		if (!expectedLanguage.equals(response.language())) {
			throw invalid("TRANSLATION_UNAVAILABLE", "Question Bank did not return the requested language");
		}
		if (!"APPROVED".equals(response.clinicalReviewStatus())) {
			throw invalid("UNAPPROVED_QUESTION_CONTENT", "Question Bank content is not clinically approved");
		}
		if (response.responseFormat() == null || response.responseFormat().isBlank()) {
			throw invalid("MISSING_RESPONSE_FORMAT", "Question Bank content has no approved response format");
		}
	}

	private InvalidQuestionContentException invalid(String code, String message) {
		return new InvalidQuestionContentException(code, message);
	}

	private record QuestionnaireApiResponse(String code, int publishedVersion) {
	}

	private record QuestionApiResponse(
			String questionnaireCode,
			int version,
			String language,
			String questionId,
			int sourceQuestionNumber,
			String text,
			String responseFormat,
			String clinicalReviewStatus) {
	}
}
