package in.neurodetect.assessment.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.assessment.routing.QuestionReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RestQuestionBankGatewayTests {

	private static final QuestionReference REFERENCE = new QuestionReference(
			"TEST-Q-001", "TEST_BANK", 1);

	private HttpServer server;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	@Test
	void usesTheRealQuestionBankPathsAndMapsApprovedContent() {
		server.createContext("/api/v1/questionnaires", exchange -> respond(exchange, 200,
				"[{\"code\":\"TEST_BANK\",\"publishedVersion\":1}]"));
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "APPROVED", "SINGLE_CHOICE")));
		RestQuestionBankGateway gateway = gateway(Duration.ofSeconds(1));

		assertThat(gateway.listPublishedQuestionnaires())
				.containsExactly(new PublishedQuestionnaire("TEST_BANK", 1));
		QuestionContent content = gateway.getQuestion(REFERENCE, "en");
		assertThat(content.reference()).isEqualTo(REFERENCE);
		assertThat(content.text()).isEqualTo("Synthetic approved adapter test question");
		assertThat(content.responseFormat()).isEqualTo("SINGLE_CHOICE");
	}

	@Test
	void reportsTimeoutAsQuestionBankUnavailable() {
		server.createContext("/api/v1/questionnaires", exchange -> {
			try {
				Thread.sleep(250);
				respond(exchange, 200, "[]");
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			catch (IOException ignored) {
				// The client is expected to close the timed-out exchange.
			}
		});

		assertThatThrownBy(() -> gateway(Duration.ofMillis(40)).listPublishedQuestionnaires())
				.isInstanceOf(QuestionBankUnavailableException.class);
	}

	@Test
	void rejectsInvalidOrMissingQuestionnaireVersions() {
		server.createContext("/api/v1/questionnaires", exchange -> respond(exchange, 200,
				"[{\"code\":\"TEST_BANK\",\"publishedVersion\":0}]"));

		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).listPublishedQuestionnaires())
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("INVALID_QUESTION_BANK_RESPONSE"));
	}

	@Test
	void rejectsMismatchedCanonicalVersionMetadata() {
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 200,
				approvedQuestion("en", 2, "APPROVED", "SINGLE_CHOICE")));

		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("INCORRECT_QUESTION_VERSION"));
	}

	@Test
	void rejectsUnavailableTranslation() {
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 200,
				approvedQuestion("hi", 1, "APPROVED", "SINGLE_CHOICE")));

		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("TRANSLATION_UNAVAILABLE"));
	}

	@Test
	void draftContentIsRejectedByTheProductionAdapter() {
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "DRAFT", "SINGLE_CHOICE")));

		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("UNAPPROVED_QUESTION_CONTENT"));
	}

	@Test
	void missingQuestionAndServerFailureAreHandledExplicitly() {
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 404, "{}"));
		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo("QUESTION_NOT_FOUND"));

		server.removeContext("/api/v1/questions/TEST-Q-001");
		server.createContext("/api/v1/questions/TEST-Q-001", exchange -> respond(exchange, 503, "{}"));
		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOf(QuestionBankUnavailableException.class);
	}

	private RestQuestionBankGateway gateway(Duration readTimeout) {
		return new RestQuestionBankGateway(
				"http://127.0.0.1:" + server.getAddress().getPort(),
				Duration.ofSeconds(1),
				readTimeout);
	}

	private String approvedQuestion(
			String language,
			int version,
			String reviewStatus,
			String responseFormat) {
		return """
				{
				  "questionnaireCode":"TEST_BANK",
				  "version":%d,
				  "language":"%s",
				  "questionId":"TEST-Q-001",
				  "sourceQuestionNumber":1,
				  "text":"Synthetic approved adapter test question",
				  "responseFormat":"%s",
				  "clinicalReviewStatus":"%s"
				}
				""".formatted(version, language, responseFormat, reviewStatus);
	}

	private void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}
}
