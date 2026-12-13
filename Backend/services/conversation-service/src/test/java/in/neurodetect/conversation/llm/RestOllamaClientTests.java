package in.neurodetect.conversation.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.conversation.llm.OllamaModels.ChatMessage;
import in.neurodetect.conversation.llm.OllamaModels.ChatOptions;
import in.neurodetect.conversation.llm.OllamaModels.ChatRequest;
import in.neurodetect.conversation.llm.OllamaModels.ChatResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RestOllamaClientTests {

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
		if (server != null) {
			server.stop(0);
		}
	}

	@Test
	void sendsChatRequestAndParsesResponse() {
		AtomicReference<String> method = new AtomicReference<>();
		AtomicReference<String> correlation = new AtomicReference<>();
		AtomicReference<String> body = new AtomicReference<>();

		server.createContext("/api/chat", exchange -> {
			method.set(exchange.getRequestMethod());
			correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
			body.set(readBody(exchange));
			respond(exchange, 200, """
					{
					  "model": "qwen3:4b",
					  "created_at": "2026-11-19T00:00:00Z",
					  "message": {
					    "role": "assistant",
					    "content": "{\\"interpretationType\\": \\"CANDIDATE_ANSWER\\", \\"candidateOptionCode\\": \\"YES\\", \\"detectedLanguage\\": \\"en\\"}"
					  },
					  "done": true
					}
					""");
		});

		MDC.put("correlationId", "test-trace-123");
		RestOllamaClient client = new RestOllamaClient(baseUrl, Duration.ofSeconds(5));

		ChatRequest request = new ChatRequest(
				"qwen3:4b",
				List.of(ChatMessage.user("Yes, definitely")),
				false,
				null,
				new ChatOptions(0.0, 256, 0.9));

		ChatResponse response = client.chat(request);

		assertThat(method.get()).isEqualTo("POST");
		assertThat(correlation.get()).isEqualTo("test-trace-123");
		assertThat(body.get()).contains("qwen3:4b");
		assertThat(response.message().content()).contains("CANDIDATE_ANSWER");
	}

	@Test
	void handlesHttpErrorGracefully() {
		server.createContext("/api/chat", exchange -> respond(exchange, 500, "Internal Server Error"));
		RestOllamaClient client = new RestOllamaClient(baseUrl, Duration.ofSeconds(5));

		ChatRequest request = new ChatRequest("qwen3:4b", List.of(ChatMessage.user("Hi")), false, null, null);

		assertThatThrownBy(() -> client.chat(request))
				.isInstanceOfSatisfying(OllamaClientException.class, ex -> {
					assertThat(ex.getErrorCode()).isEqualTo("OLLAMA_HTTP_ERROR");
					assertThat(ex.isRetryable()).isFalse();
				});
	}

	@Test
	void handlesTimeout() {
		server.createContext("/api/chat", exchange -> {
			try {
				Thread.sleep(300);
			}
			catch (InterruptedException ignored) {
			}
			respond(exchange, 200, "{}");
		});
		RestOllamaClient client = new RestOllamaClient(baseUrl, Duration.ofMillis(50));

		ChatRequest request = new ChatRequest("qwen3:4b", List.of(ChatMessage.user("Hi")), false, null, null);

		assertThatThrownBy(() -> client.chat(request))
				.isInstanceOfSatisfying(OllamaClientException.class, ex -> {
					assertThat(ex.getErrorCode()).isEqualTo("OLLAMA_TIMEOUT");
					assertThat(ex.isRetryable()).isTrue();
				});
	}

	@Test
	void isAvailableReturnsTrueWhenTagsReachable() {
		server.createContext("/api/tags", exchange -> respond(exchange, 200, "{\"models\":[]}"));
		RestOllamaClient client = new RestOllamaClient(baseUrl, Duration.ofSeconds(1));
		assertThat(client.isAvailable()).isTrue();
	}

	@Test
	void isAvailableReturnsFalseWhenUnreachable() {
		int port = server.getAddress().getPort();
		server.stop(0);
		server = null;
		RestOllamaClient client = new RestOllamaClient("http://127.0.0.1:" + port, Duration.ofMillis(100));
		assertThat(client.isAvailable()).isFalse();
	}

	private String readBody(HttpExchange exchange) throws IOException {
		return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
	}

	private void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}
}
