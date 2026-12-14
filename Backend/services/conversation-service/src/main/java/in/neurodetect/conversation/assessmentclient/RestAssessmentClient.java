package in.neurodetect.conversation.assessmentclient;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.ProgressResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmissionResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmitCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.VersionedCommand;
import in.neurodetect.conversation.exception.CorrelationIdFilter;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class RestAssessmentClient implements AssessmentClient {

	private static final Set<String> PRESERVED_CODES = Set.of(
			"ASSESSMENT_NOT_FOUND",
			"INVALID_ASSESSMENT_STATE",
			"INVALID_INTAKE",
			"INVALID_ANSWER",
			"INVALID_ANSWER_STATUS",
			"INCORRECT_QUESTION",
			"INCORRECT_QUESTION_VERSION",
			"ASSESSMENT_VERSION_CONFLICT",
			"IDEMPOTENCY_KEY_CONFLICT",
			"QUESTION_NOT_FOUND",
			"QUESTIONNAIRE_VERSION_NOT_FOUND",
			"TRANSLATION_UNAVAILABLE",
			"CONTENT_NOT_APPROVED",
			"INVALID_RESPONSE_SCHEMA",
			"UNAPPROVED_CLINICAL_POLICY");

	private final RestClient restClient;
	private final ObjectMapper objectMapper;

	@Autowired
	public RestAssessmentClient(
			@Value("${assessment-service.base-url}") String baseUrl,
			@Value("${assessment-service.connect-timeout}") Duration connectTimeout,
			@Value("${assessment-service.read-timeout}") Duration readTimeout,
			ObjectMapper objectMapper) {
		HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
		this.objectMapper = objectMapper;
	}

	RestAssessmentClient(String baseUrl, Duration connectTimeout, Duration readTimeout) {
		this(baseUrl, connectTimeout, readTimeout, new ObjectMapper());
	}

	@Override
	public StartResult start(StartCommand command) {
		return execute(() -> headers(restClient.post().uri("/api/v1/assessments").body(command))
				.retrieve().body(StartResult.class));
	}

	@Override
	public AssessmentView get(UUID assessmentId) {
		return execute(() -> headers(restClient.get().uri("/api/v1/assessments/{id}", assessmentId))
				.retrieve().body(AssessmentView.class));
	}

	@Override
	public RoutingOutcome saveIntake(UUID assessmentId, IntakeCommand command) {
		return saveIntake(assessmentId, command, "en");
	}

	@Override
	public RoutingOutcome saveIntake(UUID assessmentId, IntakeCommand command, String language) {
		String safeLang = (language == null || language.isBlank()) ? "en" : language;
		return execute(() -> headers(restClient.put().uri(uriBuilder -> uriBuilder
				.path("/api/v1/assessments/{id}/intake")
				.queryParam("language", safeLang)
				.build(assessmentId)).body(command))
				.retrieve().body(RoutingOutcome.class));
	}

	@Override
	public RoutingOutcome currentQuestion(UUID assessmentId) {
		return currentQuestion(assessmentId, "en");
	}

	@Override
	public RoutingOutcome currentQuestion(UUID assessmentId, String language) {
		String safeLang = (language == null || language.isBlank()) ? "en" : language;
		return execute(() -> headers(restClient.get().uri(uriBuilder -> uriBuilder
				.path("/api/v1/assessments/{id}/current-question")
				.queryParam("language", safeLang)
				.build(assessmentId)))
				.retrieve().body(RoutingOutcome.class));
	}

	@Override
	public AnswerResult submitAnswer(UUID assessmentId, AnswerCommand command) {
		return submitAnswer(assessmentId, command, "en");
	}

	@Override
	public AnswerResult submitAnswer(UUID assessmentId, AnswerCommand command, String language) {
		String safeLang = (language == null || language.isBlank()) ? "en" : language;
		return execute(() -> headers(restClient.post().uri(uriBuilder -> uriBuilder
				.path("/api/v1/assessments/{id}/answers")
				.queryParam("language", safeLang)
				.build(assessmentId)).body(command))
				.retrieve().body(AnswerResult.class));
	}

	@Override
	public AssessmentView pause(UUID assessmentId, VersionedCommand command) {
		return execute(() -> headers(restClient.post()
				.uri("/api/v1/assessments/{id}/pause", assessmentId).body(command))
				.retrieve().body(AssessmentView.class));
	}

	@Override
	public RoutingOutcome resume(UUID assessmentId, VersionedCommand command) {
		return execute(() -> headers(restClient.post()
				.uri("/api/v1/assessments/{id}/resume", assessmentId).body(command))
				.retrieve().body(RoutingOutcome.class));
	}

	@Override
	public ProgressResult progress(UUID assessmentId) {
		return execute(() -> headers(restClient.get().uri("/api/v1/assessments/{id}/progress", assessmentId))
				.retrieve().body(ProgressResult.class));
	}

	@Override
	public SubmissionResult submit(UUID assessmentId, SubmitCommand command) {
		return execute(() -> headers(restClient.post()
				.uri("/api/v1/assessments/{id}/submit", assessmentId).body(command))
				.retrieve().body(SubmissionResult.class));
	}

	private <T> T execute(ClientCall<T> call) {
		try {
			T response = call.execute();
			if (response == null) {
				throw invalidResponse(null);
			}
			return response;
		}
		catch (HttpStatusCodeException exception) {
			throw mapHttpFailure(exception);
		}
		catch (ResourceAccessException exception) {
			throw mapAccessFailure(exception);
		}
		catch (AssessmentClientException exception) {
			throw exception;
		}
		catch (RestClientException exception) {
			throw invalidResponse(exception);
		}
	}

	private RestClient.RequestHeadersSpec<?> headers(RestClient.RequestHeadersSpec<?> request) {
		String correlationId = MDC.get("correlationId");
		if (correlationId != null && !correlationId.isBlank()) {
			request.header(CorrelationIdFilter.HEADER_NAME, correlationId);
		}
		org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt) {
			request.header("Authorization", "Bearer " + jwt.getTokenValue());
		}
		return request;
	}

	private AssessmentClientException mapHttpFailure(HttpStatusCodeException exception) {
		if (exception.getStatusCode().is5xxServerError()) {
			return new AssessmentClientException(
					"ASSESSMENT_SERVICE_UNAVAILABLE",
					"Assessment Service returned a server error.",
					HttpStatus.SERVICE_UNAVAILABLE,
					false,
					exception);
		}
		String code = upstreamCode(exception);
		if (code == null || !PRESERVED_CODES.contains(code)) {
			code = exception.getStatusCode().value() == 404
					? "ASSESSMENT_NOT_FOUND"
					: "INVALID_INPUT";
		}
		HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
		return new AssessmentClientException(
				code,
				safeMessage(code),
				status == null ? HttpStatus.BAD_GATEWAY : status,
				false,
				exception);
	}

	private AssessmentClientException mapAccessFailure(ResourceAccessException exception) {
		if (hasCause(exception, HttpTimeoutException.class)
				|| (exception.getMessage() != null && exception.getMessage().toLowerCase().contains("timed out"))) {
			return new AssessmentClientException(
					"ASSESSMENT_SERVICE_TIMEOUT",
					"Assessment Service timed out.",
					HttpStatus.SERVICE_UNAVAILABLE,
					true,
					exception);
		}
		boolean definitelyNotConnected = hasCause(exception, ConnectException.class);
		return new AssessmentClientException(
				"ASSESSMENT_SERVICE_UNAVAILABLE",
				"Assessment Service is unavailable.",
				HttpStatus.SERVICE_UNAVAILABLE,
				!definitelyNotConnected,
				exception);
	}

	private AssessmentClientException invalidResponse(Throwable cause) {
		return new AssessmentClientException(
				"INVALID_UPSTREAM_RESPONSE",
				"Assessment Service returned an invalid response.",
				HttpStatus.BAD_GATEWAY,
				false,
				cause);
	}

	private String upstreamCode(HttpStatusCodeException exception) {
		try {
			UpstreamError error = objectMapper.readValue(exception.getResponseBodyAsString(), UpstreamError.class);
			return error == null ? null : error.code();
		}
		catch (JacksonException ignored) {
			return null;
		}
	}

	private String safeMessage(String code) {
		return switch (code) {
			case "ASSESSMENT_NOT_FOUND" -> "The linked assessment was not found.";
			case "ASSESSMENT_VERSION_CONFLICT" -> "The assessment changed before the request was applied.";
			case "INCORRECT_QUESTION", "INCORRECT_QUESTION_VERSION" -> "The answer does not match the current assessment question.";
			case "TRANSLATION_UNAVAILABLE" -> "The requested question translation is unavailable.";
			case "INVALID_RESPONSE_SCHEMA", "CONTENT_NOT_APPROVED" -> "The current question content cannot be used for this assessment.";
			default -> "Assessment Service rejected the request.";
		};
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

	@FunctionalInterface
	private interface ClientCall<T> {
		T execute();
	}

	private record UpstreamError(String code) {
	}
}
