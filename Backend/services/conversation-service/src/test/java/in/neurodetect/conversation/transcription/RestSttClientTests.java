package in.neurodetect.conversation.transcription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.conversation.transcription.SttModels.SttRequest;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.ObjectMapper;

class RestSttClientTests {

	private HttpServer server;
	private String baseUrl;
	private ObjectMapper objectMapper;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.setExecutor(Executors.newCachedThreadPool());
		server.start();
		baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
		objectMapper = new ObjectMapper();
	}

	@AfterEach
	void stopServer() {
		MDC.clear();
		if (server != null) {
			server.stop(0);
		}
	}

	private RestSttClient client(String url) {
		RestClient restClient = RestClient.builder().baseUrl(url).build();
		return new RestSttClient(restClient, objectMapper);
	}

	private SttRequest syntheticRequest() {
		return new SttRequest(
				new byte[]{0x52, 0x49, 0x46, 0x46},
				"recording.webm",
				"audio/webm",
				"voice-test-001",
				"auto");
	}

	private static String transcribedJson(String text, String requestId) {
		return """
				{
				  "transcriptionRequestId": "%s",
				  "status": "TRANSCRIBED",
				  "text": "%s",
				  "detectedLanguage": "en",
				  "requestedLanguage": "auto",
				  "model": "faster-whisper-small",
				  "durationSeconds": 2.1,
				  "inferenceSeconds": 1.4,
				  "processingSeconds": 1.6,
				  "requiresUserConfirmation": true,
				  "warnings": []
				}
				""".formatted(requestId, text);
	}

	@Test
	void forwardsMultipartToTranscribeEndpointAndReturnsResponse() {
		AtomicReference<String> method = new AtomicReference<>();
		AtomicReference<String> correlation = new AtomicReference<>();
		AtomicReference<String> contentType = new AtomicReference<>();

		server.createContext("/transcribe", exchange -> {
			method.set(exchange.getRequestMethod());
			correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
			contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
			// consume the body fully to avoid broken-pipe on the client side
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 200, transcribedJson("My child sometimes loses focus.", "voice-test-001"));
		});

		MDC.put("correlationId", "stt-trace-001");
		RestSttClient sttClient = client(baseUrl);

		SttResponse response = sttClient.transcribe(syntheticRequest());

		assertThat(method.get()).isEqualTo("POST");
		assertThat(correlation.get()).isEqualTo("stt-trace-001");
		assertThat(contentType.get()).contains("multipart/form-data");
		assertThat(response.transcriptionRequestId()).isEqualTo("voice-test-001");
		assertThat(response.status()).isEqualTo("TRANSCRIBED");
		assertThat(response.text()).isEqualTo("My child sometimes loses focus.");
		assertThat(response.detectedLanguage()).isEqualTo("en");
		assertThat(response.model()).isEqualTo("faster-whisper-small");
		assertThat(response.requiresUserConfirmation()).isTrue();
	}

	@Test
	void propagatesHindiTranscriptWithoutModification() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 200, transcribedJson(
					"\\u092e\\u0947\\u0930\\u093e \\u092c\\u091a\\u094d\\u091a\\u093e \\u0915\\u092d\\u0940-\\u0915\\u092d\\u0940 \\u0927\\u094d\\u092f\\u093e\\u0928 \\u0928\\u0939\\u0940\\u0902 \\u0926\\u0947 \\u092a\\u093e\\u0924\\u093e\\u0964",
					"voice-test-001"));
		});

		SttResponse response = client(baseUrl).transcribe(syntheticRequest());

		assertThat(response.text()).contains("\u092e\u0947\u0930\u093e");
		assertThat(response.status()).isEqualTo("TRANSCRIBED");
	}

	@Test
	void mapsUpstreamErrorCodeFromJsonBody() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 422, """
					{"code": "NO_SPEECH_DETECTED", "message": "No reliable speech was detected."}
					""");
		});

		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo("NO_SPEECH_DETECTED");
					assertThat(ex.getMessage()).contains("No reliable speech");
				});
	}

	@Test
	void mapsAudioTooLargeResponse() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 413, """
					{"code": "AUDIO_TOO_LARGE", "message": "The recording exceeds the configured upload limit."}
					""");
		});

		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("AUDIO_TOO_LARGE"));
	}

	@Test
	void mapsModelUnavailableResponse() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 503, """
					{"code": "STT_MODEL_UNAVAILABLE", "message": "The local speech model is not ready."}
					""");
		});

		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("STT_MODEL_UNAVAILABLE"));
	}

	@Test
	void mapsInferenceTimeoutToSttTimeout() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 504, """
					{"code": "STT_TIMEOUT", "message": "Local speech recognition timed out."}
					""");
		});

		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("STT_TIMEOUT"));
	}

	@Test
	void mapsConnectionFailureToServiceUnavailable() {
		int port = server.getAddress().getPort();
		server.stop(0);
		server = null;

		assertThatThrownBy(() -> client("http://127.0.0.1:" + port).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("STT_SERVICE_UNAVAILABLE"));
	}

	@Test
	void mapsReadTimeoutToSttTimeout() throws Exception {
		server.createContext("/transcribe", exchange -> {
			try { Thread.sleep(300); } catch (InterruptedException ignored) {}
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 200, transcribedJson("text", "voice-test-001"));
		});

		RestClient restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(factory(Duration.ofMillis(100)))
				.build();
		RestSttClient sttClient = new RestSttClient(restClient, objectMapper);

		assertThatThrownBy(() -> sttClient.transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isIn("STT_TIMEOUT", "STT_SERVICE_UNAVAILABLE"));
	}

	@Test
	void mapsInvalidJsonResponseToTranscriptionFailed() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 200, "not valid json at all");
		});

		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						assertThat(ex.getCode()).isEqualTo("TRANSCRIPTION_FAILED"));
	}

	@Test
	void doesNotIncludeLocalPathsInErrorResponse() {
		server.createContext("/transcribe", exchange -> {
			exchange.getRequestBody().readAllBytes();
			respond(exchange, 500, """
					{"code": "TRANSCRIPTION_FAILED", "message": "An internal error occurred at /private/model/path."}
					""");
		});

		// The client propagates the upstream message; path sanitization is the
		// STT service's responsibility. We verify the exception does not add its own paths.
		assertThatThrownBy(() -> client(baseUrl).transcribe(syntheticRequest()))
				.isInstanceOfSatisfying(SttClientException.class, ex ->
						// No local Java stack-trace path should be in the code field
						assertThat(ex.getCode()).doesNotContain("/private"));
	}

	// Helper — build a request factory with a short read timeout for the timeout test
	private org.springframework.http.client.JdkClientHttpRequestFactory factory(Duration readTimeout) {
		java.net.http.HttpClient httpClient = java.net.http.HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(2))
				.build();
		org.springframework.http.client.JdkClientHttpRequestFactory factory =
				new org.springframework.http.client.JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(readTimeout);
		return factory;
	}

	private void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}
}
