package in.neurodetect.conversation.transcription;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import in.neurodetect.conversation.exception.CorrelationIdFilter;
import in.neurodetect.conversation.transcription.SttModels.SttRequest;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class RestSttClient implements SttClient {

	private final RestClient restClient;
	private final ObjectMapper objectMapper;

	@Autowired
	public RestSttClient(
			@Value("${stt.base-url:http://127.0.0.1:8091}") String baseUrl,
			@Value("${stt.connect-timeout:5s}") Duration connectTimeout,
			@Value("${stt.read-timeout:120s}") Duration readTimeout,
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
		this.objectMapper = objectMapper;
	}

	RestSttClient(RestClient restClient, ObjectMapper objectMapper) {
		this.restClient = restClient;
		this.objectMapper = objectMapper;
	}

	@Override
	public SttResponse transcribe(SttRequest request) {
		MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
		HttpHeaders audioHeaders = new HttpHeaders();
		audioHeaders.setContentType(MediaType.parseMediaType(request.contentType()));
		multipart.add("audio", new HttpEntity<>(new ByteArrayResource(request.audio()) {
			@Override
			public String getFilename() {
				return request.filename();
			}
		}, audioHeaders));
		multipart.add("clientRequestId", request.clientRequestId());
		multipart.add("languageHint", request.languageHint());
		multipart.add("task", "transcribe");

		try {
			RestClient.RequestBodySpec requestSpec = restClient.post()
					.uri("/transcribe")
					.contentType(MediaType.MULTIPART_FORM_DATA)
					.body(multipart);
			String correlationId = MDC.get("correlationId");
			if (correlationId != null && !correlationId.isBlank()) {
				requestSpec.header(CorrelationIdFilter.HEADER_NAME, correlationId);
			}
			SttResponse response = requestSpec.retrieve().body(SttResponse.class);
			if (response == null) {
				throw invalidResponse();
			}
			return response;
		}
		catch (HttpStatusCodeException exception) {
			throw upstreamError(exception);
		}
		catch (ResourceAccessException exception) {
			if (hasCause(exception, HttpTimeoutException.class)
					|| messageContains(exception, "timed out")) {
				throw new SttClientException(
						"STT_TIMEOUT",
						"Local speech recognition timed out.",
						HttpStatus.GATEWAY_TIMEOUT,
						exception);
			}
			throw new SttClientException(
					"STT_SERVICE_UNAVAILABLE",
					"The local speech recognition service is unavailable.",
					HttpStatus.SERVICE_UNAVAILABLE,
					exception);
		}
		catch (SttClientException exception) {
			throw exception;
		}
		catch (RestClientException exception) {
			throw new SttClientException(
					"TRANSCRIPTION_FAILED",
					"The local transcription response could not be processed.",
					HttpStatus.BAD_GATEWAY,
					exception);
		}
	}

	private SttClientException upstreamError(HttpStatusCodeException exception) {
		String code = "TRANSCRIPTION_FAILED";
		String message = "The local transcription request could not be completed.";
		try {
			JsonNode body = objectMapper.readTree(exception.getResponseBodyAsString());
			if (body != null && body.has("code") && body.get("code").isTextual()) {
				code = body.get("code").asText();
			}
			if (body != null && body.has("message") && body.get("message").isTextual()) {
				message = body.get("message").asText();
			}
		}
		catch (Exception ignored) {
			// Keep the safe generic message when the private service returns malformed error JSON.
		}
		return new SttClientException(
				code,
				message,
				HttpStatus.valueOf(exception.getStatusCode().value()),
				exception);
	}

	private SttClientException invalidResponse() {
		return new SttClientException(
				"INVALID_STT_RESPONSE",
				"The local speech recognition service returned incomplete data.",
				HttpStatus.BAD_GATEWAY);
	}

	private boolean messageContains(Throwable throwable, String value) {
		return throwable.getMessage() != null
				&& throwable.getMessage().toLowerCase().contains(value.toLowerCase());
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
}

