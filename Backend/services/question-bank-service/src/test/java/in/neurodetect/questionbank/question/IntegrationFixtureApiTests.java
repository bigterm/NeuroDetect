package in.neurodetect.questionbank.question;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@ActiveProfiles({"test", "integration"})
class IntegrationFixtureApiTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void servesExplicitlySyntheticFixturesOnlyThroughAuthorizedServiceContract() throws Exception {
		mockMvc.perform(get("/api/v1/service/questionnaires")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == 'DEV_COMMON_FIXTURE')].publishedVersion").value(1))
				.andExpect(jsonPath("$[?(@.code == 'DEV_COMMON_FIXTURE')].contentStatus")
						.value("SYNTHETIC_TEST_ONLY"));

		mockMvc.perform(get("/api/v1/service/questionnaires/DEV_COMMON_FIXTURE/versions/1/questions/DEV-COMMON-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key")
					.header("X-Correlation-ID", "fixture-contract-test"))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Correlation-ID", "fixture-contract-test"))
				.andExpect(jsonPath("$.questionId").value("DEV-COMMON-001"))
				.andExpect(jsonPath("$.questionnaireCode").value("DEV_COMMON_FIXTURE"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.responseFormat").value("SINGLE_CHOICE"))
				.andExpect(jsonPath("$.options[0].code").value("YES"))
				.andExpect(jsonPath("$.options[0].label").value("Yes (synthetic fixture)"))
				.andExpect(jsonPath("$.contentStatus").value("SYNTHETIC_TEST_ONLY"))
				.andExpect(jsonPath("$.clinicalReviewStatus").value("DRAFT"));
	}

	@Test
	void returnsMeaningfulFixtureErrorEnvelope() throws Exception {
		mockMvc.perform(get("/api/v1/service/questionnaires/DEV_COMMON_FIXTURE/versions/2/questions/DEV-COMMON-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("QUESTIONNAIRE_VERSION_NOT_FOUND"));

		mockMvc.perform(get("/api/v1/service/questionnaires/DEV_COMMON_FIXTURE/versions/1/questions/DEV-COMMON-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key")
					.param("language", "hi"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("TRANSLATION_UNAVAILABLE"));
	}
}
