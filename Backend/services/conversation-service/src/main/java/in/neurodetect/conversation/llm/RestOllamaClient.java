package in.neurodetect.conversation.llm;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import in.neurodetect.conversation.exception.CorrelationIdFilter;
import in.neurodetect.conversation.llm.OllamaModels.ChatRequest;
import in.neurodetect.conversation.llm.OllamaModels.ChatResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class RestOllamaClient implements OllamaClient {

	private final RestClient restClient;
	private final RestClient healthClient;

	@Autowired
	public RestOllamaClient(
			@Value("${ollama.base-url:http://localhost:11434}") String baseUrl,
			@Value("${ollama.timeout:60s}") Duration timeout) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(3))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(timeout);
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();

		JdkClientHttpRequestFactory healthFactory = new JdkClientHttpRequestFactory(httpClient);
		healthFactory.setReadTimeout(Duration.ofSeconds(2));
		this.healthClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(healthFactory)
				.build();
	}

	RestOllamaClient(String baseUrl, Duration timeout, RestClient restClient, RestClient healthClient) {
		this.restClient = restClient;
		this.healthClient = healthClient;
	}

	@Override
	public ChatResponse chat(ChatRequest request) {
		try {
			RestClient.RequestBodySpec spec = restClient.post()
					.uri("/api/chat")
					.body(request);
			String correlationId = MDC.get("correlationId");
			if (correlationId != null && !correlationId.isBlank()) {
				spec.header(CorrelationIdFilter.HEADER_NAME, correlationId);
			}
			ChatResponse response = spec.retrieve().body(ChatResponse.class);
			if (response == null || response.message() == null || response.message().content() == null) {
				throw new OllamaClientException("INVALID_OLLAMA_RESPONSE", "Ollama returned an empty response");
			}
			return response;
		}
		catch (HttpStatusCodeException exception) {
			throw new OllamaClientException(
					"OLLAMA_HTTP_ERROR",
					"Ollama returned HTTP " + exception.getStatusCode().value(),
					false,
					exception);
		}
		catch (ResourceAccessException exception) {
			if (hasCause(exception, HttpTimeoutException.class)
					|| (exception.getMessage() != null && exception.getMessage().toLowerCase().contains("timed out"))) {
				throw new OllamaClientException("OLLAMA_TIMEOUT", "Ollama request timed out", true, exception);
			}
			boolean definitelyNotConnected = hasCause(exception, ConnectException.class);
			throw new OllamaClientException(
					"OLLAMA_UNAVAILABLE",
					"Ollama service is unavailable or unreachable",
					!definitelyNotConnected,
					exception);
		}
		catch (OllamaClientException exception) {
			throw exception;
		}
		catch (RestClientException exception) {
			throw new OllamaClientException("OLLAMA_CLIENT_ERROR", "Failed to communicate with Ollama", false, exception);
		}
	}

	@Override
	public boolean isAvailable() {
		try {
			healthClient.get().uri("/api/tags").retrieve().toBodilessEntity();
			return true;
		}
		catch (Exception ignored) {
			return false;
		}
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
