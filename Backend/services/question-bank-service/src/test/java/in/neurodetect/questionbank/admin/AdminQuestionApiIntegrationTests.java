package in.neurodetect.questionbank.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import in.neurodetect.questionbank.admin.AdminQuestionDtos.CreateAdminOptionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.CreateAdminQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.UpdateAdminQuestionRequest;
import in.neurodetect.questionbank.question.ClinicalReviewStatus;
import in.neurodetect.questionbank.question.LocalizationReviewStatus;
import in.neurodetect.questionbank.question.Question;
import in.neurodetect.questionbank.question.QuestionLocalization;
import in.neurodetect.questionbank.question.QuestionLocalizationRepository;
import in.neurodetect.questionbank.question.QuestionOption;
import in.neurodetect.questionbank.question.QuestionOptionLocalization;
import in.neurodetect.questionbank.question.QuestionOptionLocalizationRepository;
import in.neurodetect.questionbank.question.QuestionOptionRepository;
import in.neurodetect.questionbank.question.QuestionRepository;
import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class AdminQuestionApiIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private QuestionnaireRepository questionnaireRepository;

	@Autowired
	private QuestionnaireVersionRepository versionRepository;

	@Autowired
	private QuestionRepository questionRepository;

	@Autowired
	private QuestionLocalizationRepository localizationRepository;

	@Autowired
	private QuestionOptionRepository optionRepository;

	@Autowired
	private QuestionOptionLocalizationRepository optionLocalizationRepository;

	private Questionnaire asdQn;
	private QuestionnaireVersion asdVer;
	private Question asd001;

	@BeforeEach
	void setUp() {
		// Clean test state
		optionLocalizationRepository.deleteAll();
		optionRepository.deleteAll();
		localizationRepository.deleteAll();
		questionRepository.deleteAll();
		versionRepository.deleteAll();
		questionnaireRepository.deleteAll();

		// Create standard questionnaires
		asdQn = questionnaireRepository.save(Questionnaire.create(
				"CASST_ASD_PARENT", "CASST ASD Parent", "ASD Screener",
				QuestionnaireCategory.ASD, RespondentType.CAREGIVER, 18, 144));
		asdVer = versionRepository.save(QuestionnaireVersion.createDraft(asdQn, 1, "Initial"));

		Questionnaire adhdQn = questionnaireRepository.save(Questionnaire.create(
				"CASST_ADHD_PARENT", "CASST ADHD Parent", "ADHD Screener",
				QuestionnaireCategory.ADHD, RespondentType.CAREGIVER, 18, 144));
		QuestionnaireVersion adhdVer = versionRepository.save(QuestionnaireVersion.createDraft(adhdQn, 1, "Initial"));

		Questionnaire comQn = questionnaireRepository.save(Questionnaire.create(
				"CASST_COMBINED_PARENT", "CASST Combined Parent", "Common Screener",
				QuestionnaireCategory.COMBINED, RespondentType.CAREGIVER, 18, 144));
		QuestionnaireVersion comVer = versionRepository.save(QuestionnaireVersion.createDraft(comQn, 1, "Initial"));

		// Seed sample questions
		asd001 = Question.create(
				asdVer, "ASD-001", 1, "PDF p.1",
				"When your child was young, did they smile back at familiar people?",
				"en", 1, "Social interaction", "SINGLE_CHOICE", ClinicalReviewStatus.APPROVED);
		asd001.setStatus("PUBLISHED");
		asd001.setSourcePage("PDF p.1");
		asd001 = questionRepository.save(asd001);

		localizationRepository.save(QuestionLocalization.create(
				asd001, "en", "When your child was young, did they smile back at familiar people?", LocalizationReviewStatus.APPROVED));
		localizationRepository.save(QuestionLocalization.create(
				asd001, "hi", "क्या आपका बच्चा मुस्कुराता था?", LocalizationReviewStatus.APPROVED));
		localizationRepository.save(QuestionLocalization.create(
				asd001, "hi-Latn", "Kya aapka bachha smile karta tha?", LocalizationReviewStatus.APPROVED));

		QuestionOption opt1 = optionRepository.save(new QuestionOption(asd001, "YES", 1, "YES", 0));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt1, "en", "Yes", "Yes", "APPROVED"));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt1, "hi", "हाँ", "हाँ", "APPROVED"));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt1, "hi-Latn", "Haan", "Haan", "APPROVED"));

		QuestionOption opt2 = optionRepository.save(new QuestionOption(asd001, "NO", 2, "NO", 1));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt2, "en", "No", "No", "APPROVED"));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt2, "hi", "नहीं", "नहीं", "APPROVED"));
		optionLocalizationRepository.save(new QuestionOptionLocalization(opt2, "hi-Latn", "Nahi", "Nahi", "APPROVED"));

		// Seed sample ADHD question
		Question adhd001 = Question.create(
				adhdVer, "ADHD-001", 1, "PDF p.1",
				"Were problems with attention present before age 12?",
				"en", 1, "Attention", "SINGLE_CHOICE", ClinicalReviewStatus.APPROVED);
		adhd001.setStatus("PUBLISHED");
		adhd001.setSourcePage("PDF p.1");
		questionRepository.save(adhd001);

		// Seed sample COMMON question
		Question com001 = Question.create(
				comVer, "COM-001", 1, "PDF p.1",
				"Does your child have long-lasting difficulty with social interaction?",
				"en", 1, "Shared ASD/ADHD observations", "SINGLE_CHOICE", ClinicalReviewStatus.APPROVED);
		com001.setStatus("PUBLISHED");
		com001.setSourcePage("PDF p.1");
		questionRepository.save(com001);

		asdVer.moveToReview();
		asdVer.publish(java.time.Instant.now());
		versionRepository.save(asdVer);

		adhdVer.moveToReview();
		adhdVer.publish(java.time.Instant.now());
		versionRepository.save(adhdVer);

		comVer.moveToReview();
		comVer.publish(java.time.Instant.now());
		versionRepository.save(comVer);
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void shouldListQuestionsWithAccurateMetricsAndTrilingualContent() throws Exception {
		mockMvc.perform(get("/api/v1/admin/questions")
						.param("page", "0")
						.param("size", "10")
						.param("language", "hi"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.metrics.totalQuestions").value(3))
				.andExpect(jsonPath("$.metrics.asdQuestions").value(1))
				.andExpect(jsonPath("$.metrics.adhdQuestions").value(1))
				.andExpect(jsonPath("$.metrics.commonQuestions").value(1))
				.andExpect(jsonPath("$.metrics.publishedQuestions").value(3))
				.andExpect(jsonPath("$.metrics.archivedQuestions").value(0))
				.andExpect(jsonPath("$.content[0].canonicalQuestionId").value("ASD-001"))
				.andExpect(jsonPath("$.content[0].category").value("ASD"))
				.andExpect(jsonPath("$.content[0].optionsCount").value(2))
				.andExpect(jsonPath("$.content[0].previewText").value("क्या आपका बच्चा मुस्कुराता था?"));
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void shouldFilterByCategoryAndSearch() throws Exception {
		// Category filter for ADHD
		mockMvc.perform(get("/api/v1/admin/questions")
						.param("category", "ADHD")
						.param("size", "5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].category").value("ADHD"))
				.andExpect(jsonPath("$.content[0].canonicalQuestionId").value("ADHD-001"));

		// Category filter for COMMON
		mockMvc.perform(get("/api/v1/admin/questions")
						.param("category", "COMMON")
						.param("size", "5"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].category").value("COMMON"))
				.andExpect(jsonPath("$.content[0].canonicalQuestionId").value("COM-001"));

		// Search filter
		mockMvc.perform(get("/api/v1/admin/questions")
						.param("search", "smile back"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].canonicalQuestionId").value("ASD-001"));
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void shouldPerformCompleteQuestionCrudAndLifecycle() throws Exception {
		// 1. Create a draft question
		CreateAdminQuestionRequest createReq = new CreateAdminQuestionRequest(
				"ASD",
				"ASD-TEST-999",
				"Social interaction",
				"PDF p.99",
				"TEST_DOC",
				"SINGLE_CHOICE",
				"Does your child enjoy interactive games with peers?",
				"Think about peer games like tag or hide and seek.",
				"क्या आपका बच्चा साथियों के साथ खेल का आनंद लेता है?",
				"साथियों के साथ खेलने के बारे में सोचें।",
				"Kya aapka bachha sathiyon ke saath khel enjoy karta hai?",
				"Sathiyon ke saath khelne ke baare mein sochein.",
				List.of(
						new CreateAdminOptionRequest("YES", "Yes", "हाँ", "Haan", 1),
						new CreateAdminOptionRequest("NO", "No", "नहीं", "Nahi", 2),
						new CreateAdminOptionRequest("UNSURE", "Not sure", "पक्का नहीं पता", "Pakka nahi pata", 3)
				),
				"DRAFT");

		String res = mockMvc.perform(post("/api/v1/admin/questions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(createReq)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.canonicalQuestionId").value("ASD-TEST-999"))
				.andExpect(jsonPath("$.status").value("DRAFT"))
				.andExpect(jsonPath("$.optionsCount").value(3))
				.andReturn().getResponse().getContentAsString();

		UUID createdId = UUID.fromString(objectMapper.readTree(res).get("id").asText());

		// 2. Update the draft question
		UpdateAdminQuestionRequest updateReq = new UpdateAdminQuestionRequest(
				"Communication",
				"PDF p.100",
				"Does your child often initiate interactive games with peers?",
				"Updated help text.",
				"क्या आपका बच्चा अक्सर साथियों के साथ खेल शुरू करता है?",
				"अपडेटेड मदद।",
				"Kya aapka bachha aksar sathiyon ke saath khel shuru karta hai?",
				"Updated help.",
				null,
				"DRAFT");

		mockMvc.perform(put("/api/v1/admin/questions/" + createdId)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(updateReq)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.englishText").value("Does your child often initiate interactive games with peers?"))
				.andExpect(jsonPath("$.primaryDomain").value("Communication"));

		// 3. Safe delete draft succeeds
		mockMvc.perform(delete("/api/v1/admin/questions/" + createdId))
				.andExpect(status().isNoContent());

		// 4. Verify question is deleted
		mockMvc.perform(get("/api/v1/admin/questions/" + createdId))
				.andExpect(status().isNotFound());
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void shouldPreventDeletionOfPublishedQuestion() throws Exception {
		// Attempt delete on published question -> must fail with 409 Conflict
		mockMvc.perform(delete("/api/v1/admin/questions/" + asd001.getId()))
				.andExpect(status().isConflict());

		// Archive question
		mockMvc.perform(post("/api/v1/admin/questions/" + asd001.getId() + "/archive"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ARCHIVED"));

		// Restore question
		mockMvc.perform(post("/api/v1/admin/questions/" + asd001.getId() + "/restore"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PUBLISHED"));
	}
}
