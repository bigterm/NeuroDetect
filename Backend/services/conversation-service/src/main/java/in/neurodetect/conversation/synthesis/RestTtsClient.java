package in.neurodetect.conversation.synthesis;

import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import in.neurodetect.conversation.exception.CorrelationIdFilter;
import in.neurodetect.conversation.synthesis.TtsModels.TtsAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsRequest;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class RestTtsClient implements TtsClient {

	private static final int MAX_AUDIO_BYTES = 5 * 1024 * 1024;
	private final RestClient restClient;

	@Autowired
	public RestTtsClient(
			@Value("${tts.base-url:http://127.0.0.1:8092}") String baseUrl,
			@Value("${tts.connect-timeout:5s}") Duration connectTimeout,
			@Value("${tts.read-timeout:30s}") Duration readTimeout) {
		HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
	}

	RestTtsClient(RestClient restClient) {
		this.restClient = restClient;
	}

	@Override
	public TtsAudio synthesize(TtsRequest request) {
		try {
			RestClient.RequestBodySpec requestSpec = restClient.post()
					.uri("/synthesize")
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.parseMediaType("audio/wav"))
					.body(request);
			String correlationId = MDC.get("correlationId");
			if (correlationId != null && !correlationId.isBlank()) {
				requestSpec.header(CorrelationIdFilter.HEADER_NAME, correlationId);
			}
			ResponseEntity<byte[]> response = requestSpec.retrieve().toEntity(byte[].class);
			byte[] content = response.getBody();
			String contentType = response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE);
			if (content == null || content.length <= 44 || content.length > MAX_AUDIO_BYTES
					|| !startsWithRiff(content) || !"audio/wav".equals(contentType)) {
				throw invalidResponse();
			}
			return new TtsAudio(
					content,
					contentType,
					requiredHeader(response, "X-TTS-Model"),
					requiredHeader(response, "X-TTS-Language"),
					positiveDouble(response, "X-TTS-Duration-Seconds"),
					nonnegativeDouble(response, "X-TTS-Inference-Seconds"));
		}
		catch (HttpStatusCodeException exception) {
			throw new TtsClientException(
					"TTS_SYNTHESIS_FAILED",
					"Question audio could not be generated locally.",
					HttpStatus.valueOf(exception.getStatusCode().value()),
					exception);
		}
		catch (ResourceAccessException exception) {
			if (hasCause(exception, HttpTimeoutException.class)
					|| (exception.getMessage() != null && exception.getMessage().contains("timed out"))) {
				throw new TtsClientException("TTS_TIMEOUT", "Question audio generation timed out.",
						HttpStatus.GATEWAY_TIMEOUT, exception);
			}
			throw new TtsClientException("TTS_SERVICE_UNAVAILABLE",
					"Question audio is temporarily unavailable. You can continue reading and answering.",
					HttpStatus.SERVICE_UNAVAILABLE, exception);
		}
		catch (TtsClientException exception) {
			throw exception;
		}
		catch (RestClientException | NumberFormatException exception) {
			throw new TtsClientException("INVALID_TTS_RESPONSE",
					"The local speech service returned invalid audio.", HttpStatus.BAD_GATEWAY, exception);
		}
	}

	private String requiredHeader(ResponseEntity<byte[]> response, String name) {
		String value = response.getHeaders().getFirst(name);
		if (value == null || value.isBlank()) {
			throw invalidResponse();
		}
		return value;
	}

	private double positiveDouble(ResponseEntity<byte[]> response, String name) {
		double value = Double.parseDouble(requiredHeader(response, name));
		if (!Double.isFinite(value) || value <= 0) {
			throw invalidResponse();
		}
		return value;
	}

	private double nonnegativeDouble(ResponseEntity<byte[]> response, String name) {
		double value = Double.parseDouble(requiredHeader(response, name));
		if (!Double.isFinite(value) || value < 0) {
			throw invalidResponse();
		}
		return value;
	}

	private boolean startsWithRiff(byte[] content) {
		return content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F';
	}

	private boolean hasCause(Throwable throwable, Class<? extends Throwable> type) {
		for (Throwable current = throwable; current != null; current = current.getCause()) {
			if (type.isInstance(current)) return true;
		}
		return false;
	}

	private TtsClientException invalidResponse() {
		return new TtsClientException("INVALID_TTS_RESPONSE",
				"The local speech service returned invalid audio.", HttpStatus.BAD_GATEWAY);
	}
}

