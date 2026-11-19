package in.neurodetect.questionbank.question;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.persistence.EntityManager;

@AutoConfigureMockMvc
class QuestionApiIntegrationTests extends PostgreSqlIntegrationTest {

	private final MockMvc mockMvc;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;
	private final QuestionLocalizationRepository localizationRepository;
	private final JdbcTemplate jdbcTemplate;
	private final EntityManager entityManager;

	@Autowired
	QuestionApiIntegrationTests(
			MockMvc mockMvc,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository,
			QuestionLocalizationRepository localizationRepository,
			JdbcTemplate jdbcTemplate,
			EntityManager entityManager) {
		this.mockMvc = mockMvc;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
		this.localizationRepository = localizationRepository;
		this.jdbcTemplate = jdbcTemplate;
		this.entityManager = entityManager;
	}

	@Test
	void listsOnlyPublishedQuestionnaires() throws Exception {
		createPublishedQuestionnaire("CASST_API_LIST", "LIST-P", 2, true);
		createDraftQuestionnaire("CASST_API_DRAFT_LIST", "DRAFTLIST-P-001");

		mockMvc.perform(get("/api/v1/questionnaires"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.code == 'CASST_API_LIST')]").exists())
				.andExpect(jsonPath("$[?(@.code == 'CASST_API_DRAFT_LIST')]").doesNotExist())
				.andExpect(jsonPath("$[?(@.code == 'CASST_API_LIST')].publishedVersion").value(1));
	}

	@Test
	void returnsQuestionnaireMetadataWithoutExposingDraftContent() throws Exception {
		createDraftQuestionnaire("CASST_API_METADATA", "METADATA-P-001");

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_METADATA"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("CASST_API_METADATA"))
				.andExpect(jsonPath("$.category").value("ASD"))
				.andExpect(jsonPath("$.respondentType").value("CAREGIVER"))
				.andExpect(jsonPath("$.publishedVersion").isEmpty());
	}

	@Test
	void retrievesPublishedQuestionsWithStablePaginationAndApprovedTranslation() throws Exception {
		createPublishedQuestionnaire("CASST_API_PAGE", "PAGE-P", 2, true);

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_PAGE/versions/1/questions")
					.param("page", "1")
					.param("size", "1")
					.param("language", "hi")
					.header("X-Correlation-ID", "api-page-test"))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Correlation-ID", "api-page-test"))
				.andExpect(jsonPath("$.questionnaireCode").value("CASST_API_PAGE"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.language").value("hi"))
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.size").value(1))
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2))
				.andExpect(jsonPath("$.questions[0].questionId").value("PAGE-P-002"))
				.andExpect(jsonPath("$.questions[0].text").value("Approved Hindi synthetic question 2"))
				.andExpect(jsonPath("$.questions[0].clinicalReviewStatus").value("APPROVED"));
	}

	@Test
	void resolvesCanonicalQuestionAgainstTheCurrentPublishedVersion() throws Exception {
		createPublishedQuestionnaire("CASST_API_SINGLE", "SINGLE-P", 1, false);

		mockMvc.perform(get("/api/v1/questions/SINGLE-P-001"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.questionnaireCode").value("CASST_API_SINGLE"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.language").value("en"))
				.andExpect(jsonPath("$.questionId").value("SINGLE-P-001"));
	}

	@Test
	void draftQuestionsAreNotAvailableThroughPublicEndpoints() throws Exception {
		createDraftQuestionnaire("CASST_API_DRAFT", "DRAFT-P-001");

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_DRAFT/versions/1/questions"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("NO_PUBLISHED_VERSION"));

		mockMvc.perform(get("/api/v1/questions/DRAFT-P-001"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("QUESTION_NOT_FOUND"));
	}

	@Test
	void reportsUnavailableAndUnsupportedLanguagesClearly() throws Exception {
		createPublishedQuestionnaire("CASST_API_LANGUAGE", "LANGUAGE-P", 1, false);

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_LANGUAGE/versions/1/questions")
					.param("language", "hi-Latn"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("TRANSLATION_UNAVAILABLE"));

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_LANGUAGE/versions/1/questions")
					.param("language", "fr"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_LANGUAGE"));
	}

	@Test
	void returnsConsistentErrorsForInvalidIdentifiersAndPagination() throws Exception {
		mockMvc.perform(get("/api/v1/questionnaires/not-valid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_QUESTIONNAIRE_CODE"))
				.andExpect(jsonPath("$.path").value("/api/v1/questionnaires/not-valid"))
				.andExpect(jsonPath("$.correlationId").isNotEmpty());

		mockMvc.perform(get("/api/v1/questions/not-valid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_QUESTION_ID"));

		mockMvc.perform(get("/api/v1/questionnaires/CASST_API_UNKNOWN/versions/1/questions")
					.param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));
	}

	@Test
	void developmentPreviewRouteIsAbsentWithoutTheLocalProfile() throws Exception {
		mockMvc.perform(get("/api/v1/dev/questionnaires/CASST_API_DRAFT/versions/1/questions"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"));
	}

	@Test
	void serviceContractRequiresAuthorizationAndRejectsDraftContent() throws Exception {
		createDraftQuestionnaire("CASST_API_SERVICE_DRAFT", "SERVICE-DRAFT-P-001");

		mockMvc.perform(get("/api/v1/service/questionnaires"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("SERVICE_AUTHORIZATION_REQUIRED"));

		mockMvc.perform(get("/api/v1/service/questionnaires/CASST_API_SERVICE_DRAFT/versions/1/questions/SERVICE-DRAFT-P-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONTENT_NOT_APPROVED"));
	}

	@Test
	void retrievesPinnedArchivedVersionAfterVersionRollover() throws Exception {
		QuestionnaireVersion versionOne = createPublishedQuestionnaire(
				"CASST_API_ROLLOVER",
				"ROLLOVER-P",
				1,
				false);
		jdbcTemplate.update(
				"update questionnaire_versions set status = 'ARCHIVED' where id = ?",
				versionOne.getId());
		entityManager.clear();

		Questionnaire questionnaire = questionnaireRepository.findByCode("CASST_API_ROLLOVER").orElseThrow();
		QuestionnaireVersion versionTwo = versionRepository.save(
				QuestionnaireVersion.createDraft(questionnaire, 2, "Synthetic rollover version"));
		questionRepository.saveAndFlush(Question.create(
				versionTwo,
				"ROLLOVER-P-001",
				1,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Approved English synthetic question from version 2",
				"en",
				1,
				null,
				"SINGLE_CHOICE",
				ClinicalReviewStatus.APPROVED));
		versionTwo.moveToReview();
		versionTwo.publish(Instant.now());
		versionRepository.saveAndFlush(versionTwo);
		entityManager.clear();

		mockMvc.perform(get("/api/v1/service/questionnaires/CASST_API_ROLLOVER/versions/1/questions/ROLLOVER-P-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.text").value("Approved English synthetic question 1"))
				.andExpect(jsonPath("$.contentStatus").value("ARCHIVED"));

		mockMvc.perform(get("/api/v1/service/questionnaires/CASST_API_ROLLOVER/versions/2/questions/ROLLOVER-P-001")
					.header(ServiceQuestionController.SERVICE_KEY_HEADER, "test-service-key"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(2))
				.andExpect(jsonPath("$.text").value("Approved English synthetic question from version 2"))
				.andExpect(jsonPath("$.contentStatus").value("PUBLISHED"));
	}

	private QuestionnaireVersion createPublishedQuestionnaire(
			String code,
			String canonicalPrefix,
			int questionCount,
			boolean withHindi) {
		Questionnaire questionnaire = questionnaireRepository.save(Questionnaire.create(
				code,
				"Synthetic API test questionnaire",
				QuestionnaireCategory.ASD,
				RespondentType.CAREGIVER));
		QuestionnaireVersion version = versionRepository.save(
				QuestionnaireVersion.createDraft(questionnaire, 1, "Synthetic test-only content"));
		for (int number = 1; number <= questionCount; number++) {
			Question question = questionRepository.save(Question.create(
					version,
					"%s-%03d".formatted(canonicalPrefix, number),
					number,
					"SYNTHETIC_TEST_ONLY.pdf",
					"Approved English synthetic question " + number,
					"en",
					number,
					null,
					null,
					ClinicalReviewStatus.APPROVED));
			if (withHindi) {
				localizationRepository.save(QuestionLocalization.create(
						question,
						"hi",
						"Approved Hindi synthetic question " + number,
						LocalizationReviewStatus.APPROVED));
			}
		}
		questionRepository.flush();
		localizationRepository.flush();
		version.moveToReview();
		version.publish(Instant.now());
		return versionRepository.saveAndFlush(version);
	}

	private QuestionnaireVersion createDraftQuestionnaire(String code, String canonicalQuestionId) {
		Questionnaire questionnaire = questionnaireRepository.save(Questionnaire.create(
				code,
				"Synthetic draft API test questionnaire",
				QuestionnaireCategory.ASD,
				RespondentType.CAREGIVER));
		QuestionnaireVersion version = versionRepository.save(
				QuestionnaireVersion.createDraft(questionnaire, 1, "Synthetic test-only content"));
		questionRepository.saveAndFlush(Question.create(
				version,
				canonicalQuestionId,
				1,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Draft synthetic question",
				"en",
				1,
				null,
				null,
				ClinicalReviewStatus.DRAFT));
		return version;
	}
}
