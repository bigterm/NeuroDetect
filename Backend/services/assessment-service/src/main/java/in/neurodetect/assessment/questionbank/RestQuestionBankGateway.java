package in.neurodetect.assessment.questionbank;

import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import in.neurodetect.assessment.exception.CorrelationIdFilter;
import in.neurodetect.assessment.routing.QuestionReference;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@Profile("local | integration | production | (!local & !test & !integration)")
public class RestQuestionBankGateway implements QuestionBankGateway {

	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";
	private static final Set<String> PRESERVED_UPSTREAM_CODES = Set.of(
			"QUESTION_NOT_FOUND",
			"QUESTIONNAIRE_VERSION_NOT_FOUND",
			"TRANSLATION_UNAVAILABLE",
			"CONTENT_NOT_APPROVED");

	private final RestClient restClient;
	private final String serviceKey;
	private final boolean allowSyntheticContent;
	private final ObjectMapper objectMapper;
	private final ConcurrentMap<QuestionContentKey, QuestionContent> questionContentCache = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, List<AdaptivePoolQuestion>> adaptivePoolCache = new ConcurrentHashMap<>();

	@Autowired
	public RestQuestionBankGateway(
			@Value("${question-bank.base-url}") String baseUrl,
			@Value("${question-bank.connect-timeout}") Duration connectTimeout,
			@Value("${question-bank.read-timeout}") Duration readTimeout,
			@Value("${question-bank.service-key:}") String serviceKey,
			@Value("${question-bank.allow-synthetic-content:false}") boolean allowSyntheticContent,
			ObjectMapper objectMapper) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(connectTimeout)
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
		this.serviceKey = serviceKey == null ? "" : serviceKey;
		this.allowSyntheticContent = allowSyntheticContent;
		this.objectMapper = objectMapper;
	}

	RestQuestionBankGateway(String baseUrl, Duration connectTimeout, Duration readTimeout) {
		this(baseUrl, connectTimeout, readTimeout, "test-service-key", false, new ObjectMapper());
	}

	RestQuestionBankGateway(
			String baseUrl,
			Duration connectTimeout,
			Duration readTimeout,
			String serviceKey,
			boolean allowSyntheticContent) {
		this(baseUrl, connectTimeout, readTimeout, serviceKey, allowSyntheticContent, new ObjectMapper());
	}

	@Override
	public List<PublishedQuestionnaire> listPublishedQuestionnaires() {
		try {
			QuestionnaireApiResponse[] response = withServiceHeaders(restClient.get()
					.uri("/api/v1/service/questionnaires"))
					.retrieve()
					.body(QuestionnaireApiResponse[].class);
			if (response == null) {
				throw invalid("INVALID_QUESTION_BANK_RESPONSE", "Question Bank returned an empty manifest response");
			}
			return Arrays.stream(response)
					.map(this::validateManifestItem)
					.toList();
		}
		catch (HttpStatusCodeException exception) {
			throw mapHttpFailure(exception, "QUESTIONNAIRE_VERSION_NOT_FOUND");
		}
		catch (ResourceAccessException exception) {
			throw unavailable(exception);
		}
		catch (RestClientException exception) {
			throw invalid("MALFORMED_QUESTION_BANK_RESPONSE", "Question Bank returned a malformed manifest response");
		}
	}

	@Override
	public List<PublishedQuestion> listPublishedQuestions(String questionnaireCode, int version, int limit) {
		if (limit < 1 || limit > 100) {
			throw new IllegalArgumentException("Question Bank page size must be between 1 and 100");
		}
		try {
			QuestionPageApiResponse response = withServiceHeaders(restClient.get()
					.uri(uriBuilder -> uriBuilder
							.path("/api/v1/service/questionnaires/{code}/versions/{version}/questions")
							.queryParam("language", "en")
							.queryParam("page", 0)
							.queryParam("size", limit)
							.build(questionnaireCode, version)))
					.retrieve()
					.body(QuestionPageApiResponse.class);
			if (response == null
					|| !questionnaireCode.equals(response.questionnaireCode())
					|| version != response.version()
					|| !"en".equals(response.language())
					|| response.questions() == null
					|| response.questions().size() > limit) {
				throw invalid("INVALID_QUESTION_BANK_RESPONSE", "Question Bank returned invalid published question metadata");
			}
			return response.questions().stream()
					.map(this::validatePublishedQuestion)
					.toList();
		}
		catch (HttpStatusCodeException exception) {
			throw mapHttpFailure(exception, "QUESTIONNAIRE_VERSION_NOT_FOUND");
		}
		catch (ResourceAccessException exception) {
			throw unavailable(exception);
		}
		catch (RestClientException exception) {
			throw invalid("MALFORMED_QUESTION_BANK_RESPONSE", "Question Bank returned a malformed question list");
		}
	}

	@Override
	public QuestionContent getQuestion(QuestionReference reference, String language) {
		String requestedLanguage = language == null || language.isBlank() ? "en" : language;
		return questionContentCache.computeIfAbsent(
				new QuestionContentKey(reference, requestedLanguage),
				ignored -> loadQuestion(reference, requestedLanguage));
	}

	@Override
	public List<AdaptivePoolQuestion> listAdaptivePool(String language, Integer ageMonths) {
		if (allowSyntheticContent) {
			return List.of();
		}
		String lang = (language == null || language.isBlank()) ? "en" : language;
		String cacheKey = lang + ":" + (ageMonths == null ? "ALL" : ageMonths);
		return adaptivePoolCache.computeIfAbsent(cacheKey, ignored -> fetchAdaptivePool(lang, ageMonths));
	}

	private List<AdaptivePoolQuestion> fetchAdaptivePool(String language, Integer ageMonths) {
		try {
			AdaptivePoolApiResponse response = withServiceHeaders(restClient.get()
					.uri(uriBuilder -> {
						var b = uriBuilder
								.path("/api/v1/service/questionnaires/adaptive-pool")
								.queryParam("language", language)
								.queryParam("includeDuplicates", false);
						if (ageMonths != null) {
							b.queryParam("ageMonths", ageMonths);
						}
						return b.build();
					}))
					.retrieve()
					.body(AdaptivePoolApiResponse.class);
			if (response == null || response.questions() == null) {
				return List.of();
			}
			return response.questions();
		}
		catch (RestClientException exception) {
			return List.of();
		}
	}

	private QuestionContent loadQuestion(QuestionReference reference, String language) {
		try {
			QuestionApiResponse response = withServiceHeaders(restClient.get()
					.uri(uriBuilder -> uriBuilder
							.path("/api/v1/service/questionnaires/{code}/versions/{version}/questions/{questionId}")
							.queryParam("language", language)
							.build(
									reference.questionnaireCode(),
									reference.questionnaireVersion(),
									reference.questionId())))
					.retrieve()
					.body(QuestionApiResponse.class);
			validateQuestion(response, reference, language);
			return new QuestionContent(
					reference,
					response.language(),
					response.text(),
					response.responseFormat(),
					response.options().stream()
							.map(option -> new QuestionOption(option.code(), option.label()))
							.toList(),
					response.contentStatus(),
					response.voiceReadableText() != null ? response.voiceReadableText() : response.text(),
					response.exampleText());
		}
		catch (HttpStatusCodeException exception) {
			throw mapHttpFailure(exception, "QUESTION_NOT_FOUND");
		}
		catch (ResourceAccessException exception) {
			throw unavailable(exception);
		}
		catch (RestClientException exception) {
			throw invalid("MALFORMED_QUESTION_BANK_RESPONSE", "Question Bank returned a malformed question response");
		}
	}

	private PublishedQuestion validatePublishedQuestion(QuestionListItemApiResponse item) {
		if (item == null
				|| item.questionId() == null
				|| item.questionId().isBlank()
				|| item.displayOrder() < 0
				|| item.responseFormat() == null
				|| item.responseFormat().isBlank()
				|| !"APPROVED".equals(item.clinicalReviewStatus())) {
			throw invalid("CONTENT_NOT_APPROVED", "Question Bank returned an unpublished or invalid question");
		}
		return new PublishedQuestion(
				item.questionId(),
				item.displayOrder(),
				item.primaryDomain(),
				item.responseFormat());
	}

	private PublishedQuestionnaire validateManifestItem(QuestionnaireApiResponse item) {
		if (item == null || item.code() == null || item.code().isBlank() || item.publishedVersion() < 1) {
			throw invalid("INVALID_QUESTION_BANK_RESPONSE", "Question Bank returned invalid version metadata");
		}
		String expectedStatus = allowSyntheticContent ? "SYNTHETIC_TEST_ONLY" : "PUBLISHED";
		if (!expectedStatus.equals(item.contentStatus())) {
			throw invalid("CONTENT_NOT_APPROVED", "Question Bank manifest content is not approved for this profile");
		}
		return new PublishedQuestionnaire(item.code(), item.publishedVersion());
	}

	private void validateQuestion(
			QuestionApiResponse response,
			QuestionReference expected,
			String expectedLanguage) {
		if (response == null
				|| response.questionId() == null
				|| response.questionnaireCode() == null
				|| response.language() == null
				|| response.text() == null
				|| response.text().isBlank()
				|| response.options() == null
				|| response.contentStatus() == null
				|| response.clinicalReviewStatus() == null) {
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
		if (allowSyntheticContent) {
			if (!"SYNTHETIC_TEST_ONLY".equals(response.contentStatus())
					|| !"DRAFT".equals(response.clinicalReviewStatus())) {
				throw invalid("CONTENT_NOT_APPROVED", "Question Bank did not return an explicit synthetic fixture");
			}
		}
		else if (!("PUBLISHED".equals(response.contentStatus()) || "ARCHIVED".equals(response.contentStatus()))
				|| !"APPROVED".equals(response.clinicalReviewStatus())) {
			throw invalid("CONTENT_NOT_APPROVED", "Question Bank content is not approved for assessment use");
		}
		validateResponseSchema(response);
	}

	private void validateResponseSchema(QuestionApiResponse response) {
		if (response.responseFormat() == null || response.responseFormat().isBlank()) {
			throw invalid("INVALID_RESPONSE_SCHEMA", "Question Bank content has no response format");
		}
		Set<String> optionCodes = new HashSet<>();
		for (QuestionOptionApiResponse option : response.options()) {
			if (option == null
					|| option.code() == null
					|| option.code().isBlank()
					|| option.label() == null
					|| option.label().isBlank()
					|| !optionCodes.add(option.code())) {
				throw invalid("INVALID_RESPONSE_SCHEMA", "Question Bank returned invalid or duplicate response options");
			}
		}
		if (("SINGLE_CHOICE".equals(response.responseFormat())
				|| "MULTI_CHOICE".equals(response.responseFormat()))
				&& optionCodes.isEmpty()) {
			throw invalid("INVALID_RESPONSE_SCHEMA", "Question Bank returned a choice schema without options");
		}
	}

	private RestClient.RequestHeadersSpec<?> withServiceHeaders(RestClient.RequestHeadersSpec<?> request) {
		if (!serviceKey.isBlank()) {
			request.header(SERVICE_KEY_HEADER, serviceKey);
		}
		String correlationId = MDC.get("correlationId");
		if (correlationId != null && !correlationId.isBlank()) {
			request.header(CorrelationIdFilter.HEADER_NAME, correlationId);
		}
		return request;
	}

	private RuntimeException mapHttpFailure(HttpStatusCodeException exception, String fallbackCode) {
		if (exception.getStatusCode().is5xxServerError()) {
			return new QuestionBankUnavailableException(
					"QUESTION_BANK_UNAVAILABLE",
					"Question Bank returned a server error",
					exception);
		}
		String code = upstreamErrorCode(exception);
		if (code == null || !PRESERVED_UPSTREAM_CODES.contains(code)) {
			code = fallbackCode;
		}
		return invalid(code, safeMessage(code));
	}

	private String upstreamErrorCode(HttpStatusCodeException exception) {
		try {
			UpstreamApiError error = objectMapper.readValue(exception.getResponseBodyAsString(), UpstreamApiError.class);
			return error == null ? null : error.code();
		}
		catch (JacksonException ignored) {
			return null;
		}
	}

	private String safeMessage(String code) {
		return switch (code) {
			case "QUESTIONNAIRE_VERSION_NOT_FOUND" -> "The pinned questionnaire version is unavailable from Question Bank";
			case "TRANSLATION_UNAVAILABLE" -> "The requested translation is unavailable from Question Bank";
			case "CONTENT_NOT_APPROVED" -> "Question Bank content is not approved for the requested operation";
			default -> "The pinned question is unavailable from Question Bank";
		};
	}

	private QuestionBankUnavailableException unavailable(ResourceAccessException exception) {
		String code = hasCause(exception, HttpTimeoutException.class)
				|| (exception.getMessage() != null && exception.getMessage().toLowerCase().contains("timed out"))
				? "QUESTION_BANK_TIMEOUT"
				: "QUESTION_BANK_UNAVAILABLE";
		return new QuestionBankUnavailableException(code, "Question Bank timed out or could not be reached", exception);
	}

	private boolean hasCause(Throwable throwable, Class<? extends Throwable> type) {
		Throwable current = throwable;
		while (current != null) {
			if (type.isInstance(current)) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	private InvalidQuestionContentException invalid(String code, String message) {
		return new InvalidQuestionContentException(code, message);
	}

	private record QuestionnaireApiResponse(
			String code,
			int publishedVersion,
			String contentStatus) {
	}

	private record QuestionPageApiResponse(
			String questionnaireCode,
			int version,
			String language,
			int page,
			int size,
			long totalElements,
			int totalPages,
			List<QuestionListItemApiResponse> questions) {
	}

	private record QuestionListItemApiResponse(
			String questionId,
			int sourceQuestionNumber,
			int displayOrder,
			String primaryDomain,
			String text,
			String responseFormat,
			String clinicalReviewStatus) {
	}

	private record QuestionApiResponse(
			String questionnaireCode,
			int version,
			String language,
			String questionId,
			int sourceQuestionNumber,
			String text,
			String responseFormat,
			List<QuestionOptionApiResponse> options,
			String contentStatus,
			String clinicalReviewStatus,
			String voiceReadableText,
			String exampleText) {
	}

	private record AdaptivePoolApiResponse(
			String language,
			Integer ageMonths,
			String categoryFilter,
			int totalQuestions,
			List<AdaptivePoolQuestion> questions) {
	}

	private record QuestionOptionApiResponse(String code, String label) {
	}

	private record UpstreamApiError(String code) {
	}

	private record QuestionContentKey(QuestionReference reference, String language) {
	}
}
