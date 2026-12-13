package in.neurodetect.conversation.synthesis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.conversation.synthesis.TtsModels.TtsAudio;
import in.neurodetect.conversation.synthesis.TtsModels.TtsRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

class RestTtsClientTests {

	private HttpServer server;
	private String baseUrl;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.setExecutor(Executors.newCachedThreadPool());
		server.start();
		baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	void stopServer() {
		MDC.clear();
		if (server != null) server.stop(0);
	}

	@Test
	void sendsExactJsonAndValidatesWavMetadata() {
		AtomicReference<String> requestBody = new AtomicReference<>();
		AtomicReference<String> correlation = new AtomicReference<>();
		server.createContext("/synthesize", exchange -> {
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
			respondWav(exchange, validWav(), "en");
		});

		MDC.put("correlationId", "tts-trace-001");
		TtsAudio response = client(baseUrl).synthesize(request());

		assertThat(requestBody.get()).contains("\"text\":\"Exact question text\"")
				.contains("\"language\":\"en\"")
				.contains("\"synthesisRequestId\":\"question-test-001\"");
		assertThat(correlation.get()).isEqualTo("tts-trace-001");
		assertThat(response.content()).startsWith('R', 'I', 'F', 'F');
		assertThat(response.model()).isEqualTo("en_US-kristin-medium");
		assertThat(response.language()).isEqualTo("en");
		assertThat(response.durationSeconds()).isEqualTo(1.25);
	}

	@Test
	void rejectsNonWavSuccessResponse() {
		server.createContext("/synthesize", exchange -> {
			exchange.getRequestBody().readAllBytes();
			byte[] invalid = new byte[64];
			exchange.getResponseHeaders().set("Content-Type", "audio/wav");
			exchange.getResponseHeaders().set("X-TTS-Model", "model");
			exchange.getResponseHeaders().set("X-TTS-Language", "en");
			exchange.getResponseHeaders().set("X-TTS-Duration-Seconds", "1.0");
			exchange.getResponseHeaders().set("X-TTS-Inference-Seconds", "0.1");
			exchange.sendResponseHeaders(200, invalid.length);
			exchange.getResponseBody().write(invalid);
			exchange.close();
		});

		assertThatThrownBy(() -> client(baseUrl).synthesize(request()))
				.isInstanceOfSatisfying(TtsClientException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("INVALID_TTS_RESPONSE"));
	}

	@Test
	void mapsUpstreamFailureWithoutExposingItsBody() {
		server.createContext("/synthesize", exchange -> {
			exchange.getRequestBody().readAllBytes();
			byte[] body = "{\"detail\":\"private model path\"}".getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(503, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});

		assertThatThrownBy(() -> client(baseUrl).synthesize(request()))
				.isInstanceOfSatisfying(TtsClientException.class, exception -> {
					assertThat(exception.getCode()).isEqualTo("TTS_SYNTHESIS_FAILED");
					assertThat(exception.getMessage()).doesNotContain("private model path");
				});
	}

	@Test
	void mapsConnectionFailureToServiceUnavailable() {
		int port = server.getAddress().getPort();
		server.stop(0);
		server = null;

		assertThatThrownBy(() -> client("http://127.0.0.1:" + port).synthesize(request()))
				.isInstanceOfSatisfying(TtsClientException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("TTS_SERVICE_UNAVAILABLE"));
	}

	private RestTtsClient client(String url) {
		return new RestTtsClient(RestClient.builder().baseUrl(url).build());
	}

	private TtsRequest request() {
		return new TtsRequest("Exact question text", "en", "question-test-001");
	}

	private byte[] validWav() {
		byte[] wav = new byte[64];
		byte[] header = new byte[]{'R', 'I', 'F', 'F', 56, 0, 0, 0, 'W', 'A', 'V', 'E'};
		System.arraycopy(header, 0, wav, 0, header.length);
		Arrays.fill(wav, 44, wav.length, (byte) 1);
		return wav;
	}

	private void respondWav(HttpExchange exchange, byte[] wav, String language) throws IOException {
		exchange.getResponseHeaders().set("Content-Type", "audio/wav");
		exchange.getResponseHeaders().set("X-TTS-Model", "en_US-kristin-medium");
		exchange.getResponseHeaders().set("X-TTS-Language", language);
		exchange.getResponseHeaders().set("X-TTS-Duration-Seconds", "1.25");
		exchange.getResponseHeaders().set("X-TTS-Inference-Seconds", "0.2");
		exchange.sendResponseHeaders(200, wav.length);
		exchange.getResponseBody().write(wav);
		exchange.close();
	}
}
