package in.neurodetect.conversation.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import in.neurodetect.conversation.assessmentclient.AssessmentClient;
import in.neurodetect.conversation.assessmentclient.AssessmentClientException;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.PinnedQuestionnaire;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.Question;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionOption;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionReference;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.llm.AnswerInterpretationService;
import in.neurodetect.conversation.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class ConversationReliabilityIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private AssessmentClient assessmentClient;

	@MockitoSpyBean
	private ConversationStore conversationStore;

	@Autowired
	private AnswerInterpretationService answerInterpretationService;

	private UUID assessmentId;
	private Question firstQuestion;
	private Question secondQuestion;

	@BeforeEach
	void configureAssessment() {
		assessmentId = UUID.randomUUID();
		firstQuestion = question("DEV-COMMON-001", "First synthetic question?");
		secondQuestion = question("DEV-COMMON-002", "Second synthetic question?");
		when(assessmentClient.get(any())).thenReturn(view(3));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(firstQuestion, 3));
	}

	@Test
	void recoversWhenAssessmentCommittedBeforeConversationCompletion() throws Exception {
		AnswerResult authoritativeResult = new AnswerResult(
				UUID.randomUUID(), 1, outcome(secondQuestion, 4));
		when(assessmentClient.submitAnswer(any(), any())).thenReturn(authoritativeResult);
		String conversationId = start("commit-window-start");
		doThrow(new IllegalStateException("Synthetic crash after Assessment commit"))
				.doCallRealMethod()
				.when(conversationStore).complete(any(), any());

		String request = answerRequest("commit-window-answer");
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON).content(request))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

		ConversationService restartedService = new ConversationService(
				conversationStore, assessmentClient, answerInterpretationService);
		var recovered = restartedService.message(
				UUID.fromString(conversationId),
				new ConversationApiModels.MessageRequest(
						"commit-window-answer",
						ConversationApiModels.InputType.STRUCTURED_ANSWER,
						"DEV-COMMON-001",
						1,
						new ConversationApiModels.StructuredAnswer("NO", null),
						null,
						null,
						null));

		assertThat(recovered.question().questionId()).isEqualTo("DEV-COMMON-002");
		ArgumentCaptor<AnswerCommand> commands = ArgumentCaptor.forClass(AnswerCommand.class);
		verify(assessmentClient, times(2)).submitAnswer(any(), commands.capture());
		assertThat(commands.getAllValues())
				.extracting(AnswerCommand::idempotencyKey)
				.containsOnly(commands.getAllValues().getFirst().idempotencyKey());
		assertThat(jdbcTemplate.queryForObject(
				"select count(*) from chat_messages where conversation_id=?::uuid",
				Long.class,
				conversationId)).isEqualTo(3L);
		assertThat(jdbcTemplate.queryForObject(
				"select status from conversation_interactions where client_request_id='commit-window-answer'",
				String.class)).isEqualTo("COMPLETED");
	}

	@Test
	void timeoutWithUnknownOutcomeRetriesUsingSameAssessmentIdempotencyKey() throws Exception {
		AssessmentClientException timeout = new AssessmentClientException(
				"ASSESSMENT_SERVICE_TIMEOUT", "timeout", HttpStatus.SERVICE_UNAVAILABLE, true, null);
		when(assessmentClient.submitAnswer(any(), any()))
				.thenThrow(timeout)
				.thenReturn(new AnswerResult(UUID.randomUUID(), 1, outcome(secondQuestion, 4)));
		String conversationId = start("timeout-start");
		String request = answerRequest("timeout-answer");

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON).content(request))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("ASSESSMENT_SERVICE_TIMEOUT"));
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON).content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"));

		ArgumentCaptor<AnswerCommand> commands = ArgumentCaptor.forClass(AnswerCommand.class);
		verify(assessmentClient, times(2)).submitAnswer(any(), commands.capture());
		assertThat(commands.getAllValues().get(0).idempotencyKey())
				.isEqualTo(commands.getAllValues().get(1).idempotencyKey());
	}

	@Test
	void simultaneousDifferentRequestsCannotBothMutateOneConversation() throws Exception {
		CountDownLatch upstreamEntered = new CountDownLatch(1);
		CountDownLatch releaseUpstream = new CountDownLatch(1);
		when(assessmentClient.submitAnswer(any(), any())).thenAnswer(invocation -> {
			upstreamEntered.countDown();
			if (!releaseUpstream.await(5, TimeUnit.SECONDS)) {
				throw new IllegalStateException("Timed out waiting to release synthetic upstream call");
			}
			return new AnswerResult(UUID.randomUUID(), 1, outcome(secondQuestion, 4));
		});
		String conversationId = start("concurrent-start");

		CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> {
			try {
				return mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(answerRequest("concurrent-answer-a")))
						.andReturn().getResponse().getStatus();
			}
			catch (Exception exception) {
				throw new RuntimeException(exception);
			}
		});
		assertThat(upstreamEntered.await(5, TimeUnit.SECONDS)).isTrue();

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerRequest("concurrent-answer-b")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
		releaseUpstream.countDown();

		assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo(200);
		verify(assessmentClient, times(1)).submitAnswer(any(), any());
	}

	private String start(String requestId) throws Exception {
		String response = mockMvc.perform(post("/api/v1/conversations")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"assessmentId":"%s","language":"en","clientRequestId":"%s"}
							""".formatted(assessmentId, requestId)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		JsonNode json = objectMapper.readTree(response);
		return json.get("conversationId").asText();
	}

	private String answerRequest(String requestId) {
		return """
				{
				  "clientRequestId":"%s","inputType":"STRUCTURED_ANSWER",
				  "questionId":"DEV-COMMON-001","questionnaireVersion":1,
				  "answer":{"optionCode":"NO"}
				}
				""".formatted(requestId);
	}

	private AssessmentView view(long version) {
		return new AssessmentView(
				assessmentId, null, "CAREGIVER", "IN_PROGRESS", 96, "District", 48,
				Set.of("NOT_SURE"), "DEV-SYNTHETIC-ADAPTIVE", 1, "SYNTHETIC_TEST_ONLY",
				List.of(new PinnedQuestionnaire("DEV_COMMON_FIXTURE", 1)),
				new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1),
				version, Instant.now(), Instant.now(), null);
	}

	private Question question(String id, String text) {
		return new Question(
				id, "DEV_COMMON_FIXTURE", 1, "en", text, "SINGLE_CHOICE",
				List.of(new QuestionOption("YES", "Yes"), new QuestionOption("NO", "No")),
				"SYNTHETIC_TEST_ONLY");
	}

	private RoutingOutcome outcome(Question question, long version) {
		return new RoutingOutcome(
				assessmentId, "NEXT_QUESTION", question, "IN_PROGRESS", "SYNTHETIC",
				"SYNTHETIC_TEST_ONLY", version);
	}
}
