package in.neurodetect.assessment.assessment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class AssessmentApiIntegrationTests extends PostgreSqlIntegrationTest {

	private final MockMvc mockMvc;
	private final ObjectMapper objectMapper;

	@Autowired
	AssessmentApiIntegrationTests(MockMvc mockMvc, ObjectMapper objectMapper) {
		this.mockMvc = mockMvc;
		this.objectMapper = objectMapper;
	}

	@Test
	void startsAndRetrievesAPinnedAssessment() throws Exception {
		MvcResult start = mockMvc.perform(post("/api/v1/assessments")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{}")
					.header("X-Correlation-ID", "assessment-start-test"))
				.andExpect(status().isCreated())
				.andExpect(header().string("X-Correlation-ID", "assessment-start-test"))
				.andExpect(jsonPath("$.status").value("INTAKE_IN_PROGRESS"))
				.andExpect(jsonPath("$.clinicalPolicyStatus").value("SYNTHETIC_TEST_ONLY"))
				.andExpect(jsonPath("$.questionnaireVersions.length()").value(4))
				.andReturn();
		JsonNode started = json(start);
		String assessmentId = started.get("assessmentId").asText();

		mockMvc.perform(get("/api/v1/assessments/{id}", assessmentId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(assessmentId))
				.andExpect(jsonPath("$.policyId").value("DEV-SYNTHETIC-ADAPTIVE"));
	}

	@Test
	void rejectsAQuestionnaireVersionThatChangedAfterTheLauncherLoadedIt() throws Exception {
		mockMvc.perform(post("/api/v1/assessments")
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "questionnaireCode":"CASST_ADHD_PARENT",
							  "questionnaireVersion":2
							}
							"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("QUESTIONNAIRE_VERSION_CHANGED"));
	}

	@Test
	void intakeCurrentQuestionPauseAndResumeDoNotAdvanceUnexpectedly() throws Exception {
		JsonNode started = start();
		JsonNode selected = saveIntake(started);
		String assessmentId = started.get("assessmentId").asText();

		mockMvc.perform(get("/api/v1/assessments/{id}/current-question", assessmentId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"));

		MvcResult pause = mockMvc.perform(post("/api/v1/assessments/{id}/pause", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"expectedAssessmentVersion":%d}
							""".formatted(selected.get("assessmentVersion").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PAUSED"))
				.andReturn();

		mockMvc.perform(post("/api/v1/assessments/{id}/resume", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"expectedAssessmentVersion":%d}
							""".formatted(json(pause).get("assessmentVersion").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentStatus").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.question.questionId").value("DEV-COMMON-001"));
	}

	@Test
	void skipCorrectionAndSubmissionAreExposedAsAuditedOperations() throws Exception {
		JsonNode started = start();
		JsonNode current = saveIntake(started);
		String assessmentId = started.get("assessmentId").asText();
		for (int index = 0; index < 3; index++) {
			current = submitAnswer(assessmentId, current, "NO", "api-core-" + UUID.randomUUID())
					.get("routingOutcome");
		}

		MvcResult skip = mockMvc.perform(post("/api/v1/assessments/{id}/skip", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "questionId":"%s",
							  "questionnaireCode":"%s",
							  "questionnaireVersion":%d,
							  "idempotencyKey":"api-skip-%s",
							  "expectedAssessmentVersion":%d
							}
							""".formatted(
							current.at("/question/questionId").asText(),
							current.at("/question/questionnaireCode").asText(),
							current.at("/question/questionnaireVersion").asInt(),
							UUID.randomUUID(),
							current.get("assessmentVersion").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.routingOutcome.decision").value("INSUFFICIENT_INFORMATION"))
				.andReturn();
		JsonNode skipped = json(skip);

		MvcResult correction = mockMvc.perform(put(
					"/api/v1/assessments/{id}/answers/{answerId}",
					assessmentId,
					skipped.get("answerId").asText())
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "answerStatus":"ANSWERED",
							  "normalizedAnswer":"NO",
							  "answerSource":"CAREGIVER_SELECTED",
							  "idempotencyKey":"api-correction-%s",
							  "expectedAssessmentVersion":%d
							}
							""".formatted(
							UUID.randomUUID(),
							skipped.at("/routingOutcome/assessmentVersion").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.revisionNumber").value(2))
				.andExpect(jsonPath("$.routingOutcome.decision").value("ASSESSMENT_COMPLETED"))
				.andReturn();
		JsonNode corrected = json(correction);

		String submitBody = """
				{
				  "idempotencyKey":"api-submit-%s",
				  "expectedAssessmentVersion":%d
				}
				""".formatted(
				UUID.randomUUID(),
				corrected.at("/routingOutcome/assessmentVersion").asLong());
		MvcResult submitted = mockMvc.perform(post("/api/v1/assessments/{id}/submit", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(submitBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUBMITTED"))
				.andExpect(jsonPath("$.snapshotSha256").isNotEmpty())
				.andReturn();

		mockMvc.perform(post("/api/v1/assessments/{id}/submit", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(submitBody))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.snapshotId").value(json(submitted).get("snapshotId").asText()));
	}

	@Test
	void invalidTransitionsAndStaleConcurrentWritesUseTheErrorEnvelope() throws Exception {
		JsonNode started = start();
		String assessmentId = started.get("assessmentId").asText();

		mockMvc.perform(get("/api/v1/assessments/{id}/current-question", assessmentId))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_ASSESSMENT_STATE"))
				.andExpect(jsonPath("$.correlationId").isNotEmpty());
		mockMvc.perform(post("/api/v1/assessments/{id}/pause", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"expectedAssessmentVersion":%d}
							""".formatted(started.get("assessmentVersion").asLong())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_ASSESSMENT_STATE"));

		JsonNode current = saveIntake(started);
		String firstBody = answerBody(current, "NO", "api-concurrency-first");
		mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(firstBody))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerBody(current, "YES", "api-concurrency-second")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ASSESSMENT_VERSION_CONFLICT"));
	}

	@Test
	void duplicateAnswerRetryIsSafeButConflictingReuseIsRejected() throws Exception {
		JsonNode started = start();
		JsonNode current = saveIntake(started);
		String assessmentId = started.get("assessmentId").asText();
		String body = answerBody(current, "NO", "api-duplicate-key");

		MvcResult first = mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(body))
				.andExpect(status().isOk())
				.andReturn();
		mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answerId").value(json(first).get("answerId").asText()));
		mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerBody(current, "YES", "api-duplicate-key")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_CONFLICT"));
	}

	@Test
	void rejectsOutOfRangeAgeAndConcernOnsetAfterCurrentAge() throws Exception {
		JsonNode started = start();
		String assessmentId = started.get("assessmentId").asText();
		long version = started.get("assessmentVersion").asLong();

		mockMvc.perform(put("/api/v1/assessments/{id}/intake", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "ageMonths":217,
							  "district":"Pune",
							  "firstConcernAgeMonths":36,
							  "presentingConcerns":["SOCIAL_COMMUNICATION"],
							  "expectedAssessmentVersion":%d
							}
							""".formatted(version)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

		mockMvc.perform(put("/api/v1/assessments/{id}/intake", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "ageMonths":60,
							  "district":"Pune",
							  "firstConcernAgeMonths":61,
							  "presentingConcerns":["SOCIAL_COMMUNICATION"],
							  "expectedAssessmentVersion":%d
							}
							""".formatted(version)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INTAKE"));
	}

	@Test
	void developmentRoutingHistoryContainsExplanationCodes() throws Exception {
		JsonNode started = start();
		saveIntake(started);

		mockMvc.perform(get(
					"/api/v1/dev/assessments/{id}/routing-history",
					started.get("assessmentId").asText()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].decision").value("NEXT_QUESTION"))
				.andExpect(jsonPath("$[0].explanationCode").value("SYNTHETIC_CORE_CONTEXT_REQUIRED"));

		mockMvc.perform(get(
					"/api/v1/dev/assessments/{id}/question-audit",
					started.get("assessmentId").asText()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.questionId == 'DEV-COMMON-001')].administrationStatus")
						.value("NOT_ASKED"))
				.andExpect(jsonPath("$[?(@.questionId == 'DEV-COMMON-001')].currentlyEligible")
						.value(true))
				.andExpect(jsonPath("$[?(@.questionId == 'DEV-AGE-001')].eligibilityReason")
						.value("AGE_BELOW_POLICY_MINIMUM"))
				.andExpect(jsonPath("$[?(@.questionId == 'DEV-ADHD-001')].eligibilityReason")
						.value("PRESENTING_CONCERN_NOT_ACTIVATED"));
	}

	private JsonNode start() throws Exception {
		return json(mockMvc.perform(post("/api/v1/assessments")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{}"))
				.andExpect(status().isCreated())
				.andReturn());
	}

	private JsonNode saveIntake(JsonNode started) throws Exception {
		return json(mockMvc.perform(put(
					"/api/v1/assessments/{id}/intake",
					started.get("assessmentId").asText())
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "ageMonths":60,
							  "district":"Pune",
							  "firstConcernAgeMonths":36,
							  "presentingConcerns":["SOCIAL_COMMUNICATION"],
							  "expectedAssessmentVersion":%d
							}
							""".formatted(started.get("assessmentVersion").asLong())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.decision").value("NEXT_QUESTION"))
				.andReturn());
	}

	private JsonNode submitAnswer(
			String assessmentId,
			JsonNode current,
			String value,
			String idempotencyKey) throws Exception {
		return json(mockMvc.perform(post("/api/v1/assessments/{id}/answers", assessmentId)
					.contentType(MediaType.APPLICATION_JSON)
					.content(answerBody(current, value, idempotencyKey)))
				.andExpect(status().isOk())
				.andReturn());
	}

	private String answerBody(JsonNode current, String value, String idempotencyKey) {
		return """
				{
				  "questionId":"%s",
				  "questionnaireCode":"%s",
				  "questionnaireVersion":%d,
				  "answerStatus":"ANSWERED",
				  "normalizedAnswer":"%s",
				  "answerSource":"CAREGIVER_SELECTED",
				  "idempotencyKey":"%s",
				  "expectedAssessmentVersion":%d
				}
				""".formatted(
				current.at("/question/questionId").asText(),
				current.at("/question/questionnaireCode").asText(),
				current.at("/question/questionnaireVersion").asInt(),
				value,
				idempotencyKey,
				current.get("assessmentVersion").asLong());
	}

	private JsonNode json(MvcResult result) throws Exception {
		return objectMapper.readTree(result.getResponse().getContentAsByteArray());
	}
}
