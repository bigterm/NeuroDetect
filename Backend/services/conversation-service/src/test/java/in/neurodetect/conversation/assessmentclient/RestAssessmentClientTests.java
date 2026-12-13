package in.neurodetect.conversation.assessmentclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmitCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.VersionedCommand;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RestAssessmentClientTests {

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
	void mapsCreationAndCorrelationHeader() {
		AtomicReference<String> method = new AtomicReference<>();
		AtomicReference<String> correlation = new AtomicReference<>();
		AtomicReference<String> body = new AtomicReference<>();
		server.createContext("/api/v1/assessments", exchange -> {
			method.set(exchange.getRequestMethod());
			correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-ID"));
			body.set(readBody(exchange));
			respond(exchange, 201, """
					{
					  "assessmentId":"11111111-1111-1111-1111-111111111111",
					  "status":"INTAKE_IN_PROGRESS",
					  "policyId":"DEV-SYNTHETIC-ADAPTIVE",
					  "policyVersion":1,
					  "clinicalPolicyStatus":"SYNTHETIC_TEST_ONLY",
					  "questionnaireVersions":[],
					  "assessmentVersion":1
					}
					""");
		});
		MDC.put("correlationId", "conversation-correlation-test");

		var result = client().start(new StartCommand(null, "CASST_ADHD_PARENT", 3));

		assertThat(result.status()).isEqualTo("INTAKE_IN_PROGRESS");
		assertThat(method.get()).isEqualTo("POST");
		assertThat(correlation.get()).isEqualTo("conversation-correlation-test");
		assertThat(body.get()).contains("participantReference");
		assertThat(body.get()).contains("\"questionnaireCode\":\"CASST_ADHD_PARENT\"");
		assertThat(body.get()).contains("\"questionnaireVersion\":3");
	}

	@Test
	void mapsIntakeAnswerPauseResumeProgressAndSubmissionPaths() {
		UUID assessmentId = UUID.randomUUID();
		AtomicReference<String> observed = new AtomicReference<>("");
		server.createContext("/api/v1/assessments/" + assessmentId, exchange -> {
			observed.set(observed.get() + exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + "\n");
			String path = exchange.getRequestURI().getPath();
			if (path.endsWith("/intake") || path.endsWith("/resume")) {
				respond(exchange, 200, routing(assessmentId));
			}
			else if (path.endsWith("/answers")) {
				respond(exchange, 200, """
						{"answerId":"22222222-2222-2222-2222-222222222222","revisionNumber":1,"routingOutcome":%s}
						""".formatted(routing(assessmentId)));
			}
			else if (path.endsWith("/pause")) {
				respond(exchange, 200, assessment(assessmentId, "PAUSED", 4));
			}
			else if (path.endsWith("/progress")) {
				respond(exchange, 200, """
						{"assessmentId":"%s","status":"IN_PROGRESS","presentedQuestionCount":1,"activeResponseCount":0,"domainCoverage":[],"currentQuestion":null,"assessmentVersion":3}
						""".formatted(assessmentId));
			}
			else if (path.endsWith("/submit")) {
				respond(exchange, 200, """
						{"assessmentId":"%s","snapshotId":"33333333-3333-3333-3333-333333333333","snapshotSha256":"%s","status":"SUBMITTED","submittedAt":"2026-11-19T00:00:00Z","assessmentVersion":11}
						""".formatted(assessmentId, "a".repeat(64)));
			}
			else {
				respond(exchange, 200, assessment(assessmentId, "IN_PROGRESS", 3));
			}
		});
		RestAssessmentClient client = client();

		client.get(assessmentId);
		client.saveIntake(assessmentId, new IntakeCommand(96, "District", 48, Set.of("NOT_SURE"), 1L));
		client.submitAnswer(assessmentId, new AnswerCommand(
				"DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1, "ANSWERED", "NO", null,
				"CAREGIVER_SELECTED", "answer-key", 3L));
		client.pause(assessmentId, new VersionedCommand(3L));
		client.resume(assessmentId, new VersionedCommand(4L));
		client.progress(assessmentId);
		client.submit(assessmentId, new SubmitCommand("submit-key", 10L));

		assertThat(observed.get()).contains(
				"GET /api/v1/assessments/" + assessmentId,
				"PUT /api/v1/assessments/" + assessmentId + "/intake",
				"POST /api/v1/assessments/" + assessmentId + "/answers",
				"POST /api/v1/assessments/" + assessmentId + "/pause",
				"POST /api/v1/assessments/" + assessmentId + "/resume",
				"GET /api/v1/assessments/" + assessmentId + "/progress",
				"POST /api/v1/assessments/" + assessmentId + "/submit");
	}

	@Test
	void preservesSafeAssessmentErrorCode() {
		server.createContext("/api/v1/assessments", exchange -> respond(exchange, 409, """
				{"code":"INCORRECT_QUESTION_VERSION","message":"unsafe internal detail"}
				"""));

		assertThatThrownBy(() -> client().start(new StartCommand(null)))
				.isInstanceOfSatisfying(AssessmentClientException.class, exception -> {
					assertThat(exception.getCode()).isEqualTo("INCORRECT_QUESTION_VERSION");
					assertThat(exception.getMessage()).doesNotContain("unsafe internal detail");
					assertThat(exception.isOutcomeUnknown()).isFalse();
				});
	}

	@Test
	void rejectsMalformedUpstreamResponse() {
		server.createContext("/api/v1/assessments", exchange -> respond(exchange, 200, "not-json"));

		assertThatThrownBy(() -> client().start(new StartCommand(null)))
				.isInstanceOfSatisfying(AssessmentClientException.class, exception ->
						assertThat(exception.getCode()).isEqualTo("INVALID_UPSTREAM_RESPONSE"));
	}

	@Test
	void distinguishesTimeoutWithUnknownOutcome() {
		server.createContext("/api/v1/assessments", exchange -> {
			try {
				Thread.sleep(200);
			}
			catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			respond(exchange, 201, "{}");
		});
		RestAssessmentClient client = new RestAssessmentClient(
				baseUrl, Duration.ofSeconds(1), Duration.ofMillis(40));

		assertThatThrownBy(() -> client.start(new StartCommand(null)))
				.isInstanceOfSatisfying(AssessmentClientException.class, exception -> {
					assertThat(exception.getCode()).isEqualTo("ASSESSMENT_SERVICE_TIMEOUT");
					assertThat(exception.isOutcomeUnknown()).isTrue();
				});
	}

	@Test
	void connectionRefusalIsKnownNotToHaveReachedAssessment() {
		int port = server.getAddress().getPort();
		server.stop(0);
		RestAssessmentClient client = new RestAssessmentClient(
				"http://127.0.0.1:" + port, Duration.ofMillis(100), Duration.ofMillis(100));

		assertThatThrownBy(() -> client.start(new StartCommand(null)))
				.isInstanceOfSatisfying(AssessmentClientException.class, exception -> {
					assertThat(exception.getCode()).isEqualTo("ASSESSMENT_SERVICE_UNAVAILABLE");
					assertThat(exception.isOutcomeUnknown()).isFalse();
				});
		server = null;
	}

	private RestAssessmentClient client() {
		return new RestAssessmentClient(baseUrl, Duration.ofSeconds(1), Duration.ofSeconds(1));
	}

	private String assessment(UUID assessmentId, String status, long version) {
		return """
				{
				  "assessmentId":"%s","participantReference":null,"respondentType":"CAREGIVER",
				  "status":"%s","ageMonths":null,"district":null,"firstConcernAgeMonths":null,
				  "presentingConcerns":[],"policyId":"DEV-SYNTHETIC-ADAPTIVE","policyVersion":1,
				  "clinicalPolicyStatus":"SYNTHETIC_TEST_ONLY","questionnaireVersions":[],
				  "currentQuestion":null,"assessmentVersion":%d,
				  "createdAt":"2026-11-19T00:00:00Z","updatedAt":"2026-11-19T00:00:00Z","submittedAt":null
				}
				""".formatted(assessmentId, status, version);
	}

	private String routing(UUID assessmentId) {
		return """
				{
				  "assessmentId":"%s","decision":"NEXT_QUESTION",
				  "question":{"questionId":"DEV-COMMON-001","questionnaireCode":"DEV_COMMON_FIXTURE","questionnaireVersion":1,"language":"en","text":"Synthetic question?","responseFormat":"SINGLE_CHOICE","options":[{"code":"YES","label":"Yes"},{"code":"NO","label":"No"}],"contentStatus":"SYNTHETIC_TEST_ONLY"},
				  "assessmentStatus":"IN_PROGRESS","routingReason":"SYNTHETIC","clinicalPolicyStatus":"SYNTHETIC_TEST_ONLY","assessmentVersion":3
				}
				""".formatted(assessmentId);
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
