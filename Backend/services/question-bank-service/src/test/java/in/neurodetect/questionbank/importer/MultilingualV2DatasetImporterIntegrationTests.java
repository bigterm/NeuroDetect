package in.neurodetect.questionbank.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.neurodetect.questionbank.question.QuestionLocalizationRepository;
import in.neurodetect.questionbank.question.QuestionOptionLocalizationRepository;
import in.neurodetect.questionbank.question.QuestionOptionRepository;
import in.neurodetect.questionbank.question.QuestionRepository;
import in.neurodetect.questionbank.question.ServiceQuestionController;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class MultilingualV2DatasetImporterIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MultilingualV2DatasetImporter importer;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private QuestionOptionLocalizationRepository optionLocalizationRepository;

	@Autowired
	private QuestionOptionRepository optionRepository;

	@Autowired
	private QuestionLocalizationRepository localizationRepository;

	@Autowired
	private QuestionRepository questionRepository;

	@Autowired
	private QuestionnaireVersionRepository versionRepository;

	@Autowired
	private QuestionnaireRepository questionnaireRepository;

	@BeforeEach
	void cleanDb() {
		optionLocalizationRepository.deleteAll();
		optionRepository.deleteAll();
		localizationRepository.deleteAll();
		questionRepository.deleteAll();
		versionRepository.deleteAll();
		questionnaireRepository.deleteAll();
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void imports733TrilingualQuestionsIdempotentlyAndServesAdaptivePool() throws Exception {
		// 1. First import inserts all 733
		MultilingualV2DatasetImporter.V2ImportReport first = importer.importBundledDataset();
		assertThat(first.insertedQuestions()).isEqualTo(733);
		assertThat(first.alreadyPresentQuestions()).isZero();
		assertThat(first.totalQuestionsInBank()).isEqualTo(733);

		// 2. Second import is 100% idempotent
		MultilingualV2DatasetImporter.V2ImportReport second = importer.importBundledDataset();
		assertThat(second.insertedQuestions()).isZero();
		assertThat(second.alreadyPresentQuestions()).isEqualTo(733);
		assertThat(second.totalQuestionsInBank()).isEqualTo(733);

		// 3. Admin metrics match exact section totals
		mockMvc.perform(get("/api/v1/admin/questions/metrics"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalQuestions").value(733))
				.andExpect(jsonPath("$.asdQuestions").value(339))
				.andExpect(jsonPath("$.adhdQuestions").value(249))
				.andExpect(jsonPath("$.commonQuestions").value(145))
				.andExpect(jsonPath("$.publishedQuestions").value(733));

		// 4. Adaptive pool enforces service key
		mockMvc.perform(get("/api/v1/service/questionnaires/adaptive-pool"))
				.andExpect(status().isForbidden());

		// 5. Adaptive pool returns 721 deduplicated items in Hinglish with signals & examples
		mockMvc.perform(get("/api/v1/service/questionnaires/adaptive-pool")
						.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key")
						.param("language", "hi-Latn"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.language").value("hi-Latn"))
				.andExpect(jsonPath("$.totalQuestions").value(721))
				.andExpect(jsonPath("$.questions[0].voiceReadableText").isNotEmpty())
				.andExpect(jsonPath("$.questions[0].exampleText").isNotEmpty())
				.andExpect(jsonPath("$.questions[0].options[0].signalCategory").isNotEmpty());

		// 6. Red-flag filter & differential filter & age gating work
		mockMvc.perform(get("/api/v1/service/questionnaires/adaptive-pool")
						.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key")
						.param("language", "hi")
						.param("redFlagOnly", "true"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalQuestions").value(22));

		mockMvc.perform(get("/api/v1/service/questionnaires/adaptive-pool")
						.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key")
						.param("language", "en")
						.param("ageMonths", "36"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalQuestions").value(org.hamcrest.Matchers.lessThan(721)));
	}
}
