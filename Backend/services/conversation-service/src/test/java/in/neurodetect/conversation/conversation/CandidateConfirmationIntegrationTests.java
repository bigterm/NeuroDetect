package in.neurodetect.conversation.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.conversation.assessmentclient.AssessmentClient;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.PinnedQuestionnaire;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.Question;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionOption;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.QuestionReference;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartResult;
import in.neurodetect.conversation.llm.OllamaClient;
import in.neurodetect.conversation.llm.OllamaModels.ChatMessage;
import in.neurodetect.conversation.llm.OllamaModels.ChatResponse;
import in.neurodetect.conversation.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class CandidateConfirmationIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private AssessmentClient assessmentClient;

	@MockitoBean
	private OllamaClient ollamaClient;

	private UUID assessmentId;
	private Question firstQuestion;
	private Question secondQuestion;

	@BeforeEach
	void setUp() {
		assessmentId = UUID.randomUUID();
		firstQuestion = new Question(
				"DEV-COMMON-001",
				"DEV_COMMON_FIXTURE",
				1,
				"en",
				"Does your child respond when called?",
				"SINGLE_CHOICE",
				List.of(new QuestionOption("YES", "Yes"), new QuestionOption("NO", "No")),
				"SYNTHETIC_TEST_ONLY");
		secondQuestion = new Question(
				"DEV-COMMON-002",
				"DEV_COMMON_FIXTURE",
				1,
				"en",
				"Does your child make eye contact?",
				"SINGLE_CHOICE",
				List.of(new QuestionOption("YES", "Yes"), new QuestionOption("NO", "No")),
				"SYNTHETIC_TEST_ONLY");

		when(assessmentClient.start(any())).thenReturn(new StartResult(
				assessmentId,
				"INTAKE_IN_PROGRESS",
				"DEV-SYNTHETIC-ADAPTIVE",
				1,
				"SYNTHETIC_TEST_ONLY",
				List.of(new PinnedQuestionnaire("DEV_COMMON_FIXTURE", 1)),
				1));
		when(assessmentClient.saveIntake(any(), any())).thenReturn(new RoutingOutcome(
				assessmentId,
				"NEXT_QUESTION",
				firstQuestion,
				"IN_PROGRESS",
				"INTAKE_COMPLETE",
				"SYNTHETIC_TEST_ONLY",
				2));
		when(assessmentClient.get(any())).thenReturn(view("IN_PROGRESS", 2));
		when(assessmentClient.currentQuestion(any())).thenReturn(new RoutingOutcome(
				assessmentId,
				"NEXT_QUESTION",
				firstQuestion,
				"IN_PROGRESS",
				"SYNTHETIC",
				"SYNTHETIC_TEST_ONLY",
				2));
		when(assessmentClient.submitAnswer(any(), any())).thenReturn(new AnswerResult(
				UUID.randomUUID(),
				1,
				new RoutingOutcome(
						assessmentId,
						"NEXT_QUESTION",
						secondQuestion,
						"IN_PROGRESS",
						"SYNTHETIC",
						"SYNTHETIC_TEST_ONLY",
						3)));
	}

	@Test
	void freeTextProposesCandidateWithoutSubmittingToAssessmentUntilExplicitlyConfirmed() throws Exception {
		String conversationId = createAndCompleteIntake("conv-cand-001");

		when(ollamaClient.chat(any())).thenReturn(chatResponse("""
				{
				  "interpretationType": "CANDIDATE_ANSWER",
				  "candidateOptionCode": "YES",
				  "detectedLanguage": "en"
				}
				"""));

		// Step 1: Caregiver sends natural language response
		MvcResult freeTextResult = mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-msg-001",
							  "inputType": "FREE_TEXT",
							  "text": "Yes, always responds right away"
							}
							"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_CONFIRMATION"))
				.andExpect(jsonPath("$.candidateAnswer.proposedOptionCode").value("YES"))
				.andExpect(jsonPath("$.candidateAnswer.status").value("PENDING_CONFIRMATION"))
				.andExpect(jsonPath("$.message.type").value("CANDIDATE_PROPOSAL"))
				.andReturn();

		JsonNode candidateNode = json(freeTextResult).get("candidateAnswer");
		String candidateId = candidateNode.get("candidateId").asText();

		// CRITICAL CLINICAL CHECK: Assessment Service must NOT have received submitAnswer yet!
		verify(assessmentClient, never()).submitAnswer(any(), any());

		// Verify candidate answer exists in DB
		Integer pendingCount = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM candidate_answers WHERE id = ?::uuid AND status = 'PENDING_CONFIRMATION'",
				Integer.class, candidateId);
		assertThat(pendingCount).isEqualTo(1);

		// Verify current endpoint returns AWAIT_USER_CONFIRMATION and candidateAnswer
		mockMvc.perform(get("/api/v1/conversations/{id}/current", conversationId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_CONFIRMATION"))
				.andExpect(jsonPath("$.candidateAnswer.candidateId").value(candidateId));

		// Step 2: Caregiver explicitly confirms
		mockMvc.perform(post("/api/v1/conversations/{id}/confirm", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-confirm-001",
							  "candidateId": "%s"
							}
							""".formatted(candidateId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_INPUT"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"))
				.andExpect(jsonPath("$.candidateAnswer").doesNotExist());

		// Verify Assessment Service was now called exactly once
		ArgumentCaptor<AnswerCommand> captor = ArgumentCaptor.forClass(AnswerCommand.class);
		verify(assessmentClient, times(1)).submitAnswer(any(), captor.capture());
		assertThat(captor.getValue().normalizedAnswer()).isEqualTo("YES");
		assertThat(captor.getValue().questionId()).isEqualTo("DEV-COMMON-001");

		// Verify candidate answer is now CONFIRMED in DB
		String statusInDb = jdbcTemplate.queryForObject(
				"SELECT status FROM candidate_answers WHERE id = ?::uuid",
				String.class, candidateId);
		assertThat(statusInDb).isEqualTo("CONFIRMED");

		// Verify conversation active candidate is cleared
		UUID activeInConv = jdbcTemplate.queryForObject(
				"SELECT active_candidate_id FROM conversations WHERE id = ?::uuid",
				UUID.class, conversationId);
		assertThat(activeInConv).isNull();

		// Step 3: Verify idempotent replay of confirmation
		mockMvc.perform(post("/api/v1/conversations/{id}/confirm", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-confirm-001",
							  "candidateId": "%s"
							}
							""".formatted(candidateId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"));

		// Must not call Assessment Service a second time
		verify(assessmentClient, times(1)).submitAnswer(any(), any());
	}

	@Test
	void rejectingCandidateDiscardsProposalWithoutAdvancingAssessment() throws Exception {
		String conversationId = createAndCompleteIntake("conv-cand-002");

		when(ollamaClient.chat(any())).thenReturn(chatResponse("""
				{
				  "interpretationType": "CANDIDATE_ANSWER",
				  "candidateOptionCode": "YES",
				  "detectedLanguage": "en"
				}
				"""));

		MvcResult freeTextResult = mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-msg-002",
							  "inputType": "FREE_TEXT",
							  "text": "Yes he does"
							}
							"""))
				.andExpect(status().isOk())
				.andReturn();

		String candidateId = json(freeTextResult).get("candidateAnswer").get("candidateId").asText();

		// Caregiver rejects the candidate
		mockMvc.perform(post("/api/v1/conversations/{id}/reject", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-reject-001",
							  "candidateId": "%s"
							}
							""".formatted(candidateId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_INPUT"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"))
				.andExpect(jsonPath("$.message.type").value("CLARIFICATION"));

		// Assessment Service was NEVER called to submit an answer
		verify(assessmentClient, never()).submitAnswer(any(), any());

		// Candidate in DB is REJECTED
		String statusInDb = jdbcTemplate.queryForObject(
				"SELECT status FROM candidate_answers WHERE id = ?::uuid",
				String.class, candidateId);
		assertThat(statusInDb).isEqualTo("REJECTED");
	}

	@Test
	void commandMessageCanConfirmActiveCandidate() throws Exception {
		String conversationId = createAndCompleteIntake("conv-cand-003");

		when(ollamaClient.chat(any())).thenReturn(chatResponse("""
				{
				  "interpretationType": "CANDIDATE_ANSWER",
				  "candidateOptionCode": "NO",
				  "detectedLanguage": "hi-Latn"
				}
				"""));

		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-msg-003",
							  "inputType": "FREE_TEXT",
							  "text": "Nahi, dhyan nahi deta"
							}
							"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_CONFIRMATION"))
				.andExpect(jsonPath("$.candidateAnswer.proposedOptionCode").value("NO"));

		// Confirm via COMMAND message
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "clientRequestId": "cand-cmd-confirm-001",
							  "inputType": "USER_COMMAND",
							  "command": "CONFIRM"
							}
							"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.nextAction").value("AWAIT_USER_INPUT"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-002"));

		ArgumentCaptor<AnswerCommand> captor = ArgumentCaptor.forClass(AnswerCommand.class);
		verify(assessmentClient, times(1)).submitAnswer(any(), captor.capture());
		assertThat(captor.getValue().normalizedAnswer()).isEqualTo("NO");
	}

	private String createAndCompleteIntake(String prefix) throws Exception {
		MvcResult startResult = mockMvc.perform(post("/api/v1/conversations")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "language": "en",
							  "clientRequestId": "%s-start"
							}
							""".formatted(prefix)))
				.andExpect(status().isCreated())
				.andReturn();
		String conversationId = json(startResult).get("conversationId").asText();

		// Complete intake fields
		postIntake(conversationId, prefix + "-age", "AGE_MONTHS", 36, null, null);
		postIntake(conversationId, prefix + "-district", "DISTRICT", null, "New Delhi", null);
		postIntake(conversationId, prefix + "-first-concern", "FIRST_CONCERN_AGE_MONTHS", 24, null, null);
		postIntake(conversationId, prefix + "-concerns", "PRESENTING_CONCERNS", null, null, "[\"SOCIAL_COMMUNICATION\"]");

		return conversationId;
	}

	private void postIntake(String conversationId, String reqId, String field, Integer intVal, String textVal, String listVal) throws Exception {
		String body;
		if (intVal != null) {
			body = """
					{"clientRequestId":"%s","inputType":"INTAKE_RESPONSE","intake":{"field":"%s","integerValue":%d}}
					""".formatted(reqId, field, intVal);
		}
		else if (textVal != null) {
			body = """
					{"clientRequestId":"%s","inputType":"INTAKE_RESPONSE","intake":{"field":"%s","textValue":"%s"}}
					""".formatted(reqId, field, textVal);
		}
		else {
			body = """
					{"clientRequestId":"%s","inputType":"INTAKE_RESPONSE","intake":{"field":"%s","values":%s}}
					""".formatted(reqId, field, listVal);
		}
		mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
				.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk());
	}

	private AssessmentView view(String status, long version) {
		return new AssessmentView(
				assessmentId,
				UUID.randomUUID(),
				"CAREGIVER",
				status,
				36,
				"New Delhi",
				24,
				Set.of("SOCIAL_COMMUNICATION"),
				"DEV-SYNTHETIC-ADAPTIVE",
				1,
				"SYNTHETIC_TEST_ONLY",
				List.of(new PinnedQuestionnaire("DEV_COMMON_FIXTURE", 1)),
				null,
				version,
				Instant.parse("2026-11-19T00:00:00Z"),
				Instant.parse("2026-11-19T00:00:00Z"),
				null);
	}

	private ChatResponse chatResponse(String content) {
		return ChatResponse.text("qwen3:4b", content);
	}

	private JsonNode json(MvcResult result) throws Exception {
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}
}
