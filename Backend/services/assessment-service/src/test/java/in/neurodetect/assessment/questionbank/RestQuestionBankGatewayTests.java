package in.neurodetect.assessment.questionbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.assessment.routing.QuestionReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RestQuestionBankGatewayTests {

	private static final QuestionReference REFERENCE = new QuestionReference(
			"TEST-Q-001", "TEST_BANK", 1);
	private static final String MANIFEST_PATH = "/api/v1/service/questionnaires";
	private static final String QUESTION_LIST_PATH =
			"/api/v1/service/questionnaires/TEST_BANK/versions/1/questions";
	private static final String QUESTION_PATH =
			"/api/v1/service/questionnaires/TEST_BANK/versions/1/questions/TEST-Q-001";

	private HttpServer server;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	@AfterEach
	void stopServer() {
		MDC.clear();
		server.stop(0);
	}

	@Test
	void usesVersionQualifiedServicePathsAndMapsApprovedOptions() {
		AtomicReference<String> suppliedServiceKey = new AtomicReference<>();
		server.createContext(MANIFEST_PATH, exchange -> {
			suppliedServiceKey.set(exchange.getRequestHeaders().getFirst("X-NeuroDetect-Service-Key"));
			respond(exchange, 200,
					"[{\"code\":\"TEST_BANK\",\"publishedVersion\":1,\"contentStatus\":\"PUBLISHED\"}]");
		});
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "APPROVED", "PUBLISHED", yesNoOptions())));
		RestQuestionBankGateway gateway = gateway(Duration.ofSeconds(1));

		assertThat(gateway.listPublishedQuestionnaires())
				.containsExactly(new PublishedQuestionnaire("TEST_BANK", 1));
		QuestionContent content = gateway.getQuestion(REFERENCE, "en");
		assertThat(suppliedServiceKey.get()).isEqualTo("test-service-key");
		assertThat(content.reference()).isEqualTo(REFERENCE);
		assertThat(content.text()).isEqualTo("Synthetic approved adapter test question");
		assertThat(content.responseFormat()).isEqualTo("SINGLE_CHOICE");
		assertThat(content.options())
				.extracting(QuestionOption::code)
				.containsExactly("YES", "NO");
		assertThat(content.options())
				.extracting(QuestionOption::label)
				.containsExactly("Yes", "No");
	}

	@Test
	void acceptsOnlyExplicitSyntheticFixturesWhenIntegrationModeIsEnabled() {
		server.createContext(MANIFEST_PATH, exchange -> respond(exchange, 200,
				"[{\"code\":\"TEST_BANK\",\"publishedVersion\":1,\"contentStatus\":\"SYNTHETIC_TEST_ONLY\"}]"));
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "DRAFT", "SYNTHETIC_TEST_ONLY", syntheticYesNoOptions())));
		RestQuestionBankGateway gateway = new RestQuestionBankGateway(
				baseUrl(), Duration.ofSeconds(1), Duration.ofSeconds(1), "integration-key", true);

		assertThat(gateway.listPublishedQuestionnaires())
				.containsExactly(new PublishedQuestionnaire("TEST_BANK", 1));
		assertThat(gateway.getQuestion(REFERENCE, "en").contentStatus())
				.isEqualTo("SYNTHETIC_TEST_ONLY");
	}

	@Test
	void listsOnlyApprovedQuestionsFromTheRequestedPublishedVersion() {
		server.createContext(QUESTION_LIST_PATH, exchange -> respond(exchange, 200, """
				{
				  "questionnaireCode":"TEST_BANK",
				  "version":1,
				  "language":"en",
				  "page":0,
				  "size":15,
				  "totalElements":1,
				  "totalPages":1,
				  "questions":[{
				    "questionId":"TEST-Q-001",
				    "sourceQuestionNumber":1,
				    "displayOrder":10,
				    "primaryDomain":"INATTENTION",
				    "text":"Approved question",
				    "responseFormat":"SINGLE_CHOICE",
				    "clinicalReviewStatus":"APPROVED"
				  }]
				}
				"""));

		assertThat(gateway(Duration.ofSeconds(1)).listPublishedQuestions("TEST_BANK", 1, 15))
				.containsExactly(new PublishedQuestion("TEST-Q-001", 10, "INATTENTION", "SINGLE_CHOICE"));
	}

	@Test
	void propagatesCorrelationIdToQuestionBank() {
		AtomicReference<String> upstreamCorrelationId = new AtomicReference<>();
		server.createContext(MANIFEST_PATH, exchange -> {
			upstreamCorrelationId.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
			respond(exchange, 200, "[]");
		});
		MDC.put("correlationId", "cross-service-correlation-42");

		gateway(Duration.ofSeconds(1)).listPublishedQuestionnaires();

		assertThat(upstreamCorrelationId.get()).isEqualTo("cross-service-correlation-42");
	}

	@Test
	void reportsTimeoutWithSpecificSafeCode() {
		server.createContext(MANIFEST_PATH, exchange -> {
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
				.isInstanceOfSatisfying(QuestionBankUnavailableException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo("QUESTION_BANK_TIMEOUT"));
	}

	@Test
	void rejectsInvalidManifestAndMalformedSuccessBodies() {
		server.createContext(MANIFEST_PATH, exchange -> respond(exchange, 200,
				"[{\"code\":\"TEST_BANK\",\"publishedVersion\":0,\"contentStatus\":\"PUBLISHED\"}]"));
		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).listPublishedQuestionnaires())
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("INVALID_QUESTION_BANK_RESPONSE"));

		server.removeContext(MANIFEST_PATH);
		server.createContext(MANIFEST_PATH, exchange -> respond(exchange, 200, "{not-json"));
		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).listPublishedQuestionnaires())
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("MALFORMED_QUESTION_BANK_RESPONSE"));
	}

	@Test
	void rejectsMismatchedVersionTranslationAndResponseSchema() {
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("en", 2, "APPROVED", "PUBLISHED", yesNoOptions())));
		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"INCORRECT_QUESTION_VERSION");

		server.removeContext(QUESTION_PATH);
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("hi", 1, "APPROVED", "PUBLISHED", yesNoOptions())));
		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"TRANSLATION_UNAVAILABLE");

		server.removeContext(QUESTION_PATH);
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "APPROVED", "PUBLISHED", "[]")));
		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"INVALID_RESPONSE_SCHEMA");
	}

	@Test
	void productionAdapterRejectsDraftOrSyntheticContent() {
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 200,
				approvedQuestion("en", 1, "DRAFT", "SYNTHETIC_TEST_ONLY", syntheticYesNoOptions())));

		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"CONTENT_NOT_APPROVED");
	}

	@Test
	void preservesActualQuestionBankErrorEnvelopeCodes() {
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 404, """
				{
				  "code":"QUESTIONNAIRE_VERSION_NOT_FOUND",
				  "message":"internal upstream detail",
				  "path":"/redacted",
				  "correlationId":"upstream-id"
				}
				"""));

		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"QUESTIONNAIRE_VERSION_NOT_FOUND");
	}

	@Test
	void mapsQuestionNotFoundAndServerFailureSafely() {
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 404, "{}"));
		assertCode(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"),
				"QUESTION_NOT_FOUND");

		server.removeContext(QUESTION_PATH);
		server.createContext(QUESTION_PATH, exchange -> respond(exchange, 503, "{}"));
		assertThatThrownBy(() -> gateway(Duration.ofSeconds(1)).getQuestion(REFERENCE, "en"))
				.isInstanceOfSatisfying(QuestionBankUnavailableException.class,
						exception -> assertThat(exception.getErrorCode())
								.isEqualTo("QUESTION_BANK_UNAVAILABLE"));
	}

	private void assertCode(ThrowingCall call, String expectedCode) {
		assertThatThrownBy(call::run)
				.isInstanceOfSatisfying(InvalidQuestionContentException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(expectedCode));
	}

	private RestQuestionBankGateway gateway(Duration readTimeout) {
		return new RestQuestionBankGateway(baseUrl(), Duration.ofSeconds(1), readTimeout);
	}

	private String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	private String approvedQuestion(
			String language,
			int version,
			String reviewStatus,
			String contentStatus,
			String options) {
		return """
				{
				  "questionnaireCode":"TEST_BANK",
				  "version":%d,
				  "language":"%s",
				  "questionId":"TEST-Q-001",
				  "sourceQuestionNumber":1,
				  "text":"Synthetic approved adapter test question",
				  "responseFormat":"SINGLE_CHOICE",
				  "options":%s,
				  "contentStatus":"%s",
				  "clinicalReviewStatus":"%s"
				}
				""".formatted(version, language, options, contentStatus, reviewStatus);
	}

	private String yesNoOptions() {
		return "[{\"code\":\"YES\",\"label\":\"Yes\"},{\"code\":\"NO\",\"label\":\"No\"}]";
	}

	private String syntheticYesNoOptions() {
		return "[{\"code\":\"YES\",\"label\":\"Yes (synthetic fixture)\"},"
				+ "{\"code\":\"NO\",\"label\":\"No (synthetic fixture)\"}]";
	}

	private void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().set("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	@FunctionalInterface
	private interface ThrowingCall {
		void run();
	}
}
