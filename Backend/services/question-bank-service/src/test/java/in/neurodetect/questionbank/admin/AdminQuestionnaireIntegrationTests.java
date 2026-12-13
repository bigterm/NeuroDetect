package in.neurodetect.questionbank.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionnaireRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateVersionRequest;
import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class AdminQuestionnaireIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void shouldPerformCompleteAdminQuestionnaireLifecycle() throws Exception {
		// 1. Create a draft questionnaire
		String code = "TEST_Q_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
		CreateQuestionnaireRequest createReq = new CreateQuestionnaireRequest(
				code,
				"Test Admin Questionnaire",
				"Description for test admin questionnaire",
				QuestionnaireCategory.ASD,
				RespondentType.CAREGIVER,
				18,
				72,
				"Notes for initial draft",
				"{\"scoring_type\":\"SUM\",\"threshold\":3}");

		String createRes = mockMvc.perform(post("/api/v1/admin/questionnaires")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(createReq)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.code").value(code))
				.andExpect(jsonPath("$.versions[0].versionNumber").value(1))
				.andExpect(jsonPath("$.versions[0].status").value("DRAFT"))
				.andReturn().getResponse().getContentAsString();

		UUID questionnaireId = UUID.fromString(objectMapper.readTree(createRes).get("id").asText());
		UUID versionId = UUID.fromString(objectMapper.readTree(createRes).get("versions").get(0).get("id").asText());

		// 2. Add question to draft version
		CreateQuestionRequest questionReq = new CreateQuestionRequest(
				"TQ-001",
				1,
				"MCHAT",
				"Does your child look at you when you call their name?",
				"en",
				1,
				"SOCIAL_COMMUNICATION",
				"SINGLE_CHOICE",
				"SINGLE_CHOICE",
				"[{\"code\":\"YES\",\"label\":\"Yes\",\"score\":0},{\"code\":\"NO\",\"label\":\"No\",\"score\":1}]",
				null,
				"{\"risk_answer\":\"NO\"}",
				true,
				true);

		mockMvc.perform(post("/api/v1/admin/questionnaires/" + questionnaireId + "/versions/" + versionId + "/questions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(questionReq)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.canonicalQuestionId").value("TQ-001"))
				.andExpect(jsonPath("$.clinicalReviewStatus").value("APPROVED"));

		// 3. Publish the version
		mockMvc.perform(put("/api/v1/admin/questionnaires/" + questionnaireId + "/versions/" + versionId + "/publish"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.versions[0].status").value("PUBLISHED"));

		// 4. Verify it appears in public list
		mockMvc.perform(get("/api/v1/questionnaires"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == '" + code + "')].publishedVersion").value(1));

		// 5. Create version 2 from previous
		CreateVersionRequest v2Req = new CreateVersionRequest("Version 2 updates", null, true);
		String v2Res = mockMvc.perform(post("/api/v1/admin/questionnaires/" + questionnaireId + "/versions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(v2Req)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.versions[0].versionNumber").value(2))
				.andExpect(jsonPath("$.versions[0].status").value("DRAFT"))
				.andReturn().getResponse().getContentAsString();

		// 6. Archive version 1
		mockMvc.perform(put("/api/v1/admin/questionnaires/" + questionnaireId + "/versions/" + versionId + "/archive"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.versions[1].status").value("ARCHIVED"));
	}
}
