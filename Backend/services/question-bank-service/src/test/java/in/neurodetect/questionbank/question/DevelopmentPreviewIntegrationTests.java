package in.neurodetect.questionbank.question;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@ActiveProfiles({"test", "local"})
class DevelopmentPreviewIntegrationTests extends PostgreSqlIntegrationTest {

	private final MockMvc mockMvc;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;

	@Autowired
	DevelopmentPreviewIntegrationTests(
			MockMvc mockMvc,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository) {
		this.mockMvc = mockMvc;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
	}

	@Test
	void localProfileProvidesExplicitlyProvisionalDraftPreview() throws Exception {
		Questionnaire questionnaire = questionnaireRepository.save(Questionnaire.create(
				"CASST_LOCAL_PREVIEW",
				"Synthetic preview questionnaire",
				QuestionnaireCategory.COMBINED,
				RespondentType.CAREGIVER));
		QuestionnaireVersion version = versionRepository.save(
				QuestionnaireVersion.createDraft(questionnaire, 1, "Synthetic test-only content"));
		questionRepository.saveAndFlush(Question.create(
				version,
				"PREVIEW-P-001",
				1,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Draft preview synthetic question",
				"en",
				1,
				null,
				null,
				ClinicalReviewStatus.DRAFT));

		mockMvc.perform(get("/api/v1/dev/questionnaires/CASST_LOCAL_PREVIEW/versions/1/questions"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.provisionalContent").value(true))
				.andExpect(jsonPath("$.versionStatus").value("DRAFT"))
				.andExpect(jsonPath("$.questions[0].questionId").value("PREVIEW-P-001"))
				.andExpect(jsonPath("$.questions[0].clinicalReviewStatus").value("DRAFT"));
	}
}
