package in.neurodetect.conversation.conversation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.conversation.assessmentclient.AssessmentClient;
import in.neurodetect.conversation.assessmentclient.AssessmentClientException;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.DomainCoverage;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.PinnedQuestionnaire;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.ProgressResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.Question;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionOption;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionReference;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmissionResult;
import in.neurodetect.conversation.support.PostgreSqlIntegrationTest;
import in.neurodetect.conversation.transcription.SttClient;
import in.neurodetect.conversation.transcription.SttModels.SttResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class ConversationApiIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private AssessmentClient assessmentClient;

	@MockitoBean
	private SttClient sttClient;

	private UUID assessmentId;
	private Question firstQuestion;
	private Question secondQuestion;

	@BeforeEach
	void configureAssessment() {
		assessmentId = UUID.randomUUID();
		firstQuestion = question("DEV-COMMON-001", "DEV_COMMON_FIXTURE", "First synthetic question?");
		secondQuestion = question("DEV-COMMON-002", "DEV_COMMON_FIXTURE", "Second synthetic question?");
		when(assessmentClient.start(any())).thenReturn(new StartResult(
				assessmentId,
				"INTAKE_IN_PROGRESS",
				"DEV-SYNTHETIC-ADAPTIVE",
				1,
				"SYNTHETIC_TEST_ONLY",
				List.of(new PinnedQuestionnaire("DEV_COMMON_FIXTURE", 1)),
				1));
		when(assessmentClient.get(any())).thenReturn(view("INTAKE_IN_PROGRESS", 1, null));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
	}

	@Test
	void createsPersistsAndReplaysConversationWithoutSecondAssessment() throws Exception {
		MvcResult created = start("start-create-001", null)
				.andExpect(status().isCreated())
				.andExpect(header().string("X-Correlation-ID", "conversation-test"))
				.andExpect(jsonPath("$.conversationStatus").value("ACTIVE"))
				.andExpect(jsonPath("$.assessmentStatus").value("INTAKE_IN_PROGRESS"))
				.andExpect(jsonPath("$.message.type").value("INTAKE_QUESTION"))
				.andExpect(jsonPath("$.developmentOnly").value(true))
				.andReturn();
		JsonNode first = json(created);
		String conversationId = first.get("conversationId").asText();

		start("start-create-001", null)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.conversationId").value(conversationId));
		verify(assessmentClient, times(1)).start(any());

		mockMvc.perform(get("/api/v1/conversations/{id}", conversationId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(assessmentId.toString()))
				.andExpect(jsonPath("$.language").value("en"));
		assertCounts(1, 1, 1);
	}

	@Test
	void rejectsUnsupportedAndUnavailableLanguagesHonestly() throws Exception {
		mockMvc.perform(post("/api/v1/conversations")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"language":"fr","clientRequestId":"language-fr"}
							"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_LANGUAGE"));

		when(assessmentClient.start(any())).thenReturn(new StartResult(
				UUID.randomUUID(), "INITIALIZING", "DEV-SYNTHETIC-ADAPTIVE", 1, "SYNTHETIC_TEST_ONLY", List.of(), 0));
		mockMvc.perform(post("/api/v1/conversations")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"language":"hi","clientRequestId":"language-hi"}
							"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.language").value("hi"));
		verify(assessmentClient).start(any());
	}

	@Test
	void collectsDraftIntakeThenSubmitsAuthoritativeIntakeAndPersistsHistory() throws Exception {
		String conversationId = json(start("intake-start", null).andReturn()).get("conversationId").asText();
		when(assessmentClient.saveIntake(any(), any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));

		intake(conversationId, "intake-age", "AGE_MONTHS", "\"integerValue\":96")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message.type").value("INTAKE_QUESTION"));
		intake(conversationId, "intake-district", "DISTRICT", "\"textValue\":\"Synthetic District\"")
				.andExpect(status().isOk());
		intake(conversationId, "intake-onset", "FIRST_CONCERN_AGE_MONTHS", "\"integerValue\":48")
				.andExpect(status().isOk());
		intake(conversationId, "intake-concerns", "PRESENTING_CONCERNS",
				"\"values\":[\"ATTENTION_CONCENTRATION\"]")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"))
				.andExpect(jsonPath("$.question.options[0].label").exists());

		verify(assessmentClient).saveIntake(any(), any(IntakeCommand.class));
		mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
					.param("page", "0").param("size", "4"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(9))
				.andExpect(jsonPath("$.totalPages").value(3))
				.andExpect(jsonPath("$.messages[0].type").value("INTAKE_QUESTION"))
				.andExpect(jsonPath("$.messages[1].type").value("INTAKE_RESPONSE"));
		assertCounts(1, 5, 9);
	}

	@Test
	void structuredAnswerRoutesAuthoritativelyAndSameRequestDoesNotDuplicate() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		when(assessmentClient.submitAnswer(any(), any())).thenReturn(new AnswerResult(
				UUID.randomUUID(), 1, outcome("NEXT_QUESTION", "IN_PROGRESS", secondQuestion, 4)));
		String conversationId = json(start("answer-start", assessmentId).andReturn())
				.get("conversationId").asText();

		String request = answerRequest("answer-001", "DEV-COMMON-001", 1, "NO");
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON).content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"))
				.andExpect(jsonPath("$.message.text").value("Second synthetic question?"));
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON).content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"));

		verify(assessmentClient, times(1)).submitAnswer(any(), any(AnswerCommand.class));
		assertCounts(1, 2, 3);
	}

	@Test
	void repeatedCurrentQuestionReadsPreserveExactWordingWithoutAddingMessages() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		String conversationId = json(start("current-read-start", assessmentId).andReturn())
				.get("conversationId").asText();

		mockMvc.perform(get("/api/v1/conversations/{id}/current", conversationId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message.text").value("First synthetic question?"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"));
		mockMvc.perform(get("/api/v1/conversations/{id}/current", conversationId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message.text").value("First synthetic question?"));

		assertCounts(1, 1, 1);
		org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
				"select text_content from chat_messages where conversation_id = ?::uuid",
				String.class,
				conversationId)).isEqualTo("First synthetic question?");
	}

	@Test
	void transcriptionReturnsEditableDraftWithoutPersistingOrAdvancingAssessment() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		when(sttClient.transcribe(any())).thenReturn(new SttResponse(
				"transcribe-001",
				"TRANSCRIBED",
				"My child sometimes finds it difficult to stay focused.",
				"en",
				"auto",
				"faster-whisper-small",
				3.24,
				2.65,
				2.72,
				true,
				List.of()));
		String conversationId = json(start("transcription-start", assessmentId).andReturn())
				.get("conversationId").asText();
		long interactionsBefore = jdbcTemplate.queryForObject(
				"select count(*) from conversation_interactions", Long.class);
		long messagesBefore = jdbcTemplate.queryForObject(
				"select count(*) from chat_messages", Long.class);
		MockMultipartFile audio = new MockMultipartFile(
				"audio", "recording.webm", "audio/webm", new byte[] { 0x1a, 0x45, (byte) 0xdf, (byte) 0xa3 });

		mockMvc.perform(multipart("/api/v1/conversations/{id}/transcriptions", conversationId)
				.file(audio)
				.param("clientRequestId", "transcribe-001")
				.param("languageHint", "auto"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conversationId").value(conversationId))
				.andExpect(jsonPath("$.transcriptionRequestId").value("transcribe-001"))
				.andExpect(jsonPath("$.transcript.text")
						.value("My child sometimes finds it difficult to stay focused."))
				.andExpect(jsonPath("$.transcript.editable").value(true))
				.andExpect(jsonPath("$.requiresUserConfirmation").value(true));

		org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
				"select count(*) from conversation_interactions", Long.class)).isEqualTo(interactionsBefore);
		org.assertj.core.api.Assertions.assertThat(jdbcTemplate.queryForObject(
				"select count(*) from chat_messages", Long.class)).isEqualTo(messagesBefore);
		verify(assessmentClient, never()).submitAnswer(any(), any());
		verify(sttClient).transcribe(any());
	}

	@Test
	void rejectsWrongQuestionVersionAndOptionWithoutAdvancingAssessment() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		String conversationId = json(start("validation-start", assessmentId).andReturn())
				.get("conversationId").asText();

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerRequest("wrong-question", "DEV-COMMON-999", 1, "NO")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INCORRECT_QUESTION"));
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerRequest("wrong-version", "DEV-COMMON-001", 2, "NO")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INCORRECT_QUESTION_VERSION"));
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerRequest("wrong-option", "DEV-COMMON-001", 1, "MAYBE")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_ANSWER"));
		verify(assessmentClient, never()).submitAnswer(any(), any());
	}

	@Test
	void freeTextIsPersistedAsClarificationAndNeverClassifiedOrForwarded() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		String conversationId = json(start("free-text-start", assessmentId).andReturn())
				.get("conversationId").asText();

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId":"free-text-001",
							  "inputType":"FREE_TEXT",
							  "text":"My child sometimes does not listen."
							}
							"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.message.type").value("CLARIFICATION"))
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_INPUT"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"));
		verify(assessmentClient, never()).submitAnswer(any(), any());
		assertCounts(1, 2, 3);
	}

	@Test
	void unresolvedAnswerIsForwardedWithoutInventingANegativeAnswer() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 3,
				new QuestionReference(firstQuestion.questionId(), firstQuestion.questionnaireCode(), 1)));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 3));
		when(assessmentClient.submitAnswer(any(), any())).thenReturn(new AnswerResult(
				UUID.randomUUID(), 1, outcome("NEXT_QUESTION", "IN_PROGRESS", secondQuestion, 4)));
		String conversationId = json(start("unresolved-start", assessmentId).andReturn())
				.get("conversationId").asText();

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId":"unresolved-answer",
							  "inputType":"STRUCTURED_ANSWER",
							  "questionId":"DEV-COMMON-001",
							  "questionnaireVersion":1,
							  "answer":{"answerStatus":"UNRESOLVED"}
							}
							"""))
				.andExpect(status().isOk());

		org.mockito.ArgumentCaptor<AnswerCommand> command = org.mockito.ArgumentCaptor.forClass(AnswerCommand.class);
		verify(assessmentClient).submitAnswer(org.mockito.ArgumentMatchers.eq(assessmentId), command.capture());
		org.assertj.core.api.Assertions.assertThat(command.getValue().answerStatus()).isEqualTo("UNRESOLVED");
		org.assertj.core.api.Assertions.assertThat(command.getValue().normalizedAnswer()).isNull();
	}

	@Test
	void pauseResumeAndProgressUseAssessmentAsAuthority() throws Exception {
		when(assessmentClient.get(any()))
				.thenReturn(view("IN_PROGRESS", 3, new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1)))
				.thenReturn(view("IN_PROGRESS", 3, new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1)))
				.thenReturn(view("PAUSED", 4, new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1)));
		when(assessmentClient.pause(any(), any())).thenReturn(view("PAUSED", 4,
				new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1)));
		when(assessmentClient.resume(any(), any())).thenReturn(outcome(
				"NEXT_QUESTION", "IN_PROGRESS", firstQuestion, 5));
		when(assessmentClient.progress(any())).thenReturn(new ProgressResult(
				assessmentId, "IN_PROGRESS", 1, 0,
				List.of(new DomainCoverage("DEVELOPMENTAL_HISTORY", "PARTIAL", 0, 1)),
				new QuestionReference("DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1), 5));
		String conversationId = json(start("lifecycle-start", assessmentId).andReturn())
				.get("conversationId").asText();

		lifecycle(conversationId, "pause", "pause-001")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conversationStatus").value("PAUSED"));
		lifecycle(conversationId, "resume", "resume-001")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conversationStatus").value("ACTIVE"));
		mockMvc.perform(get("/api/v1/conversations/{id}/progress", conversationId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.presentedQuestionCount").value(1))
				.andExpect(jsonPath("$.domains[0].domain").value("DEVELOPMENTAL_HISTORY"))
				.andExpect(jsonPath("$.furtherResponsesNeeded").value(true));
	}

	@Test
	void submitsAndReplaysSubmissionWithoutSecondSnapshotRequest() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("READY_TO_SUBMIT", 10, null));
		when(assessmentClient.currentQuestion(any())).thenReturn(outcome(
				"ASSESSMENT_COMPLETED", "READY_TO_SUBMIT", null, 10));
		UUID snapshotId = UUID.randomUUID();
		when(assessmentClient.submit(any(), any())).thenReturn(new SubmissionResult(
				assessmentId, snapshotId, "a".repeat(64), "SUBMITTED", Instant.now(), 11));
		String conversationId = json(start("submit-start", assessmentId).andReturn())
				.get("conversationId").asText();

		lifecycle(conversationId, "submit", "submit-001")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.conversationStatus").value("COMPLETED"))
				.andExpect(jsonPath("$.submissionReference").value(snapshotId.toString()))
				.andExpect(jsonPath("$.message.text").value(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("diagnosis of"))));
		lifecycle(conversationId, "submit", "submit-001")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.submissionReference").value(snapshotId.toString()));
		verify(assessmentClient, times(1)).submit(any(), any());
	}

	@Test
	void submittedAssessmentRejectsFurtherOrdinaryAnswers() throws Exception {
		when(assessmentClient.get(any())).thenReturn(view("SUBMITTED", 11, null));
		String conversationId = json(start("submitted-start", assessmentId).andReturn())
				.get("conversationId").asText();

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerRequest("answer-after-submit", "DEV-COMMON-001", 1, "NO")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_CONVERSATION_STATE"));
		verify(assessmentClient, never()).submitAnswer(any(), any());
	}

	@Test
	void safelyRetriesDefiniteConnectionFailureButBlocksUnknownCreationOutcome() throws Exception {
		AssessmentClientException connectionFailure = new AssessmentClientException(
				"ASSESSMENT_SERVICE_UNAVAILABLE", "unavailable", HttpStatus.SERVICE_UNAVAILABLE, false, null);
		when(assessmentClient.start(any())).thenThrow(connectionFailure).thenReturn(new StartResult(
				assessmentId, "INTAKE_IN_PROGRESS", "DEV-SYNTHETIC-ADAPTIVE", 1,
				"SYNTHETIC_TEST_ONLY", List.of(), 1));

		start("retryable-start", null)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("ASSESSMENT_SERVICE_UNAVAILABLE"));
		start("retryable-start", null)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.assessmentId").value(assessmentId.toString()));

		AssessmentClientException timeout = new AssessmentClientException(
				"ASSESSMENT_SERVICE_TIMEOUT", "timeout", HttpStatus.SERVICE_UNAVAILABLE, true, null);
		when(assessmentClient.start(any())).thenThrow(timeout);
		start("unknown-start", null)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("START_RECONCILIATION_REQUIRED"));
		start("unknown-start", null)
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("START_RECONCILIATION_REQUIRED"));
	}

	@Test
	void conflictingReuseOfClientRequestIdReturnsConflict() throws Exception {
		start("conflicting-start", null).andExpect(status().isCreated());
		start("conflicting-start", UUID.randomUUID())
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DUPLICATE_REQUEST_CONFLICT"));
	}

	private org.springframework.test.web.servlet.ResultActions start(String clientRequestId, UUID linkedAssessment)
			throws Exception {
		String assessment = linkedAssessment == null ? "null" : "\"" + linkedAssessment + "\"";
		return mockMvc.perform(post("/api/v1/conversations")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-Correlation-ID", "conversation-test")
				.content("""
						{
						  "assessmentId":%s,
						  "language":"en",
						  "clientRequestId":"%s"
						}
						""".formatted(assessment, clientRequestId)));
	}

	private org.springframework.test.web.servlet.ResultActions intake(
			String conversationId,
			String requestId,
			String field,
			String valueJson) throws Exception {
		return mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "clientRequestId":"%s",
						  "inputType":"INTAKE_RESPONSE",
						  "intake":{"field":"%s",%s}
						}
						""".formatted(requestId, field, valueJson)));
	}

	private org.springframework.test.web.servlet.ResultActions lifecycle(
			String conversationId,
			String operation,
			String requestId) throws Exception {
		return mockMvc.perform(post("/api/v1/conversations/{id}/{operation}", conversationId, operation)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"clientRequestId":"%s"}
						""".formatted(requestId)));
	}

	private String answerRequest(String requestId, String questionId, int version, String option) {
		return """
				{
				  "clientRequestId":"%s",
				  "inputType":"STRUCTURED_ANSWER",
				  "questionId":"%s",
				  "questionnaireVersion":%d,
				  "answer":{"optionCode":"%s"}
				}
				""".formatted(requestId, questionId, version, option);
	}

	private Question question(String id, String code, String text) {
		return new Question(
				id, code, 1, "en", text, "SINGLE_CHOICE",
				List.of(new QuestionOption("YES", "Yes (synthetic fixture)"),
						new QuestionOption("NO", "No (synthetic fixture)")),
				"SYNTHETIC_TEST_ONLY");
	}

	private RoutingOutcome outcome(String decision, String status, Question question, long version) {
		return new RoutingOutcome(
				assessmentId, decision, question, status, "SYNTHETIC_REASON",
				"SYNTHETIC_TEST_ONLY", version);
	}

	private AssessmentView view(String status, long version, QuestionReference currentQuestion) {
		return new AssessmentView(
				assessmentId, null, "CAREGIVER", status,
				null, null, null, Set.of(),
				"DEV-SYNTHETIC-ADAPTIVE", 1, "SYNTHETIC_TEST_ONLY",
				List.of(new PinnedQuestionnaire("DEV_COMMON_FIXTURE", 1)),
				currentQuestion, version, Instant.now(), Instant.now(),
				"SUBMITTED".equals(status) ? Instant.now() : null);
	}

	private JsonNode json(MvcResult result) throws Exception {
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	private void assertCounts(int conversations, int interactions, int messages) {
		org.assertj.core.api.Assertions.assertThat(
				jdbcTemplate.queryForObject("select count(*) from conversations", Long.class))
				.isEqualTo((long) conversations);
		org.assertj.core.api.Assertions.assertThat(
				jdbcTemplate.queryForObject("select count(*) from conversation_interactions", Long.class))
				.isEqualTo((long) interactions);
		org.assertj.core.api.Assertions.assertThat(
				jdbcTemplate.queryForObject("select count(*) from chat_messages", Long.class))
				.isEqualTo((long) messages);
	}
}
