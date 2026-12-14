package in.neurodetect.questionbank.importer;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class MultilingualV2DatasetImporter {

	public static final String DATASET_CLASSPATH = "question-import/neurodetect-v2-733-trilingual.json";
	public static final String DATASET_TAG = "neurodetect-v2-733";

	private static final Logger LOGGER = LoggerFactory.getLogger(MultilingualV2DatasetImporter.class);

	private final ObjectMapper objectMapper;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;
	private final QuestionLocalizationRepository localizationRepository;
	private final QuestionOptionRepository optionRepository;
	private final QuestionOptionLocalizationRepository optionLocalizationRepository;

	public MultilingualV2DatasetImporter(
			ObjectMapper objectMapper,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository,
			QuestionLocalizationRepository localizationRepository,
			QuestionOptionRepository optionRepository,
			QuestionOptionLocalizationRepository optionLocalizationRepository) {
		this.objectMapper = objectMapper;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
		this.localizationRepository = localizationRepository;
		this.optionRepository = optionRepository;
		this.optionLocalizationRepository = optionLocalizationRepository;
	}

	public record DatasetPayload(
			String datasetVersion,
			String sourceDocument,
			int totalQuestions,
			Map<String, Integer> countsBySection,
			List<DatasetQuestion> questions) {}

	public record DatasetQuestion(
			int globalIndex,
			int sourceRow,
			String questionnaireCode,
			String sectionCategory,
			String canonicalQuestionId,
			String canonicalAlias,
			int sourceQuestionNumber,
			int displayOrder,
			String primaryDomain,
			int minAgeMonths,
			int maxAgeMonths,
			boolean isDifferential,
			boolean isRedFlag,
			boolean isMedicalRuleOut,
			String settingContext,
			double informationWeight,
			String duplicateOf,
			String en,
			String hi,
			String hiLatn,
			String exampleEn,
			String exampleHi,
			String exampleHiLatn,
			List<DatasetOption> options) {}

	public record DatasetOption(
			String code,
			int order,
			String en,
			String hi,
			String hiLatn,
			String signalCategory,
			int scoringWeight,
			boolean isUncertain,
			boolean isNotApplicable) {}

	public record V2ImportReport(
			String datasetVersion,
			int questionnairesProcessed,
			int insertedQuestions,
			int alreadyPresentQuestions,
			int totalQuestionsInBank,
			Map<String, Integer> publishedVersions) {}

	@Transactional
	public V2ImportReport importBundledDataset() {
		DatasetPayload payload = loadPayload();
		return importPayload(payload);
	}

	public DatasetPayload loadPayload() {
		ClassPathResource resource = new ClassPathResource(DATASET_CLASSPATH);
		if (!resource.exists()) {
			throw new QuestionImportException("Bundled v2 dataset resource not found: " + DATASET_CLASSPATH);
		}
		try (InputStream in = resource.getInputStream()) {
			DatasetPayload payload = objectMapper.readValue(in, DatasetPayload.class);
			if (payload == null || payload.questions() == null || payload.questions().isEmpty()) {
				throw new QuestionImportException("Bundled v2 dataset is empty");
			}
			return payload;
		} catch (IOException ex) {
			throw new QuestionImportException("Failed to read bundled v2 dataset", ex);
		}
	}

	@Transactional
	public V2ImportReport importPayload(DatasetPayload payload) {
		Map<String, List<DatasetQuestion>> byCode = new LinkedHashMap<>();
		for (DatasetQuestion q : payload.questions()) {
			byCode.computeIfAbsent(q.questionnaireCode(), k -> new ArrayList<>()).add(q);
		}

		int inserted = 0;
		int alreadyPresent = 0;
		Map<String, Integer> publishedVersions = new LinkedHashMap<>();

		for (Map.Entry<String, List<DatasetQuestion>> entry : byCode.entrySet()) {
			String code = entry.getKey();
			List<DatasetQuestion> sectionQuestions = entry.getValue();
			Questionnaire questionnaire = ensureQuestionnaire(code);

			Optional<QuestionnaireVersion> existingPublished = versionRepository
					.findByQuestionnaireAndStatus(questionnaire, QuestionnaireVersionStatus.PUBLISHED);

			if (existingPublished.isPresent()
					&& existingPublished.get().getNotes() != null
					&& existingPublished.get().getNotes().contains(DATASET_TAG)
					&& questionRepository.countByQuestionnaireVersion_Id(existingPublished.get().getId()) == sectionQuestions.size()) {
				alreadyPresent += sectionQuestions.size();
				publishedVersions.put(code, existingPublished.get().getVersionNumber());
				continue;
			}

			int nextVersionNumber = versionRepository.findByQuestionnaireOrderByVersionNumberDesc(questionnaire)
					.stream()
					.mapToInt(QuestionnaireVersion::getVersionNumber)
					.max()
					.orElse(0) + 1;

			String versionNotes = "NeuroDetect v2 trilingual adaptive question bank (" + DATASET_TAG + ")";
			QuestionnaireVersion newVersion = versionRepository.saveAndFlush(
					QuestionnaireVersion.createDraft(questionnaire, nextVersionNumber, versionNotes));

			List<Question> savedQuestions = new ArrayList<>(sectionQuestions.size());
			List<QuestionLocalization> localizations = new ArrayList<>(sectionQuestions.size() * 3);
			List<QuestionOption> optionsToSave = new ArrayList<>(sectionQuestions.size() * 4);
			List<QuestionOptionLocalization> optLocalizations = new ArrayList<>(sectionQuestions.size() * 12);

			for (DatasetQuestion dq : sectionQuestions) {
				Question q = Question.create(
						newVersion,
						dq.canonicalQuestionId(),
						dq.sourceQuestionNumber(),
						payload.sourceDocument(),
						dq.en(),
						"en",
						dq.displayOrder(),
						dq.primaryDomain(),
						"SINGLE_CHOICE",
						ClinicalReviewStatus.APPROVED);
				q.setStatus("PUBLISHED");
				q.setCanonicalAlias(dq.canonicalAlias());
				q.setSourcePage("Row " + dq.sourceRow());
				q.setMinAgeMonths(dq.minAgeMonths());
				q.setMaxAgeMonths(dq.maxAgeMonths());
				q.setDifferential(dq.isDifferential());
				q.setRedFlag(dq.isRedFlag());
				q.setMedicalRuleOut(dq.isMedicalRuleOut());
				q.setSettingContext(dq.settingContext());
				q.setInformationWeight(dq.informationWeight());
				q.setDuplicateOfCanonicalId(dq.duplicateOf());
				q.setAllowedResponses(serializeAllowedOptionCodes(dq.options()));
				savedQuestions.add(q);

				localizations.add(buildLocalization(q, "en", dq.en(), dq.exampleEn()));
				localizations.add(buildLocalization(q, "hi", dq.hi(), dq.exampleHi()));
				localizations.add(buildLocalization(q, "hi-Latn", dq.hiLatn(), dq.exampleHiLatn()));

				for (DatasetOption optDto : dq.options()) {
					QuestionOption opt = new QuestionOption(
							q,
							optDto.code(),
							optDto.order(),
							optDto.code(),
							optDto.scoringWeight());
					opt.setSignalCategory(optDto.signalCategory());
					opt.setUncertain(optDto.isUncertain());
					opt.setNotApplicable(optDto.isNotApplicable());
					optionsToSave.add(opt);

					optLocalizations.add(new QuestionOptionLocalization(opt, "en", optDto.en(), optDto.en(), "APPROVED"));
					optLocalizations.add(new QuestionOptionLocalization(opt, "hi", optDto.hi(), optDto.hi(), "APPROVED"));
					optLocalizations.add(new QuestionOptionLocalization(opt, "hi-Latn", optDto.hiLatn(), optDto.hiLatn(), "APPROVED"));
				}
			}

			questionRepository.saveAll(savedQuestions);
			questionRepository.flush();

			localizationRepository.saveAll(localizations);
			localizationRepository.flush();

			optionRepository.saveAll(optionsToSave);
			optionRepository.flush();

			optionLocalizationRepository.saveAll(optLocalizations);
			optionLocalizationRepository.flush();

			// Archive prior published version so v1 historical assessments stay intact while v2 becomes active
			if (existingPublished.isPresent()) {
				QuestionnaireVersion prior = existingPublished.get();
				prior.archive();
				versionRepository.saveAndFlush(prior);
			}

			newVersion.moveToReview();
			newVersion.publish(Instant.now());
			versionRepository.saveAndFlush(newVersion);

			inserted += sectionQuestions.size();
			publishedVersions.put(code, newVersion.getVersionNumber());
			LOGGER.info("Published {} v{} with {} trilingual adaptive questions",
					code, newVersion.getVersionNumber(), sectionQuestions.size());
		}

		int totalActive = (int) questionRepository.countByQuestionnaireVersion_StatusNot(QuestionnaireVersionStatus.ARCHIVED);
		return new V2ImportReport(
				payload.datasetVersion(),
				byCode.size(),
				inserted,
				alreadyPresent,
				totalActive,
				publishedVersions);
	}

	private Questionnaire ensureQuestionnaire(String code) {
		return questionnaireRepository.findByCode(code).orElseGet(() -> {
			QuestionnaireCategory category;
			String name;
			String description;
			switch (code) {
				case "CASST_ASD_PARENT" -> {
					category = QuestionnaireCategory.ASD;
					name = "NeuroDetect ASD Caregiver Screening Bank";
					description = "Atomic trilingual Autism Spectrum screening questions for caregivers (ages 18m–18y).";
				}
				case "CASST_ADHD_PARENT" -> {
					category = QuestionnaireCategory.ADHD;
					name = "NeuroDetect ADHD Caregiver Screening Bank";
					description = "Atomic trilingual ADHD screening questions for caregivers (ages 18m–18y).";
				}
				case "CASST_COMBINED_PARENT" -> {
					category = QuestionnaireCategory.COMBINED;
					name = "NeuroDetect Differential & Combined Screening Bank";
					description = "Trilingual ASD vs ADHD differential and ASD+ADHD comorbidity screening items.";
				}
				default -> throw new QuestionImportException("Unsupported questionnaire code: " + code);
			}
			return questionnaireRepository.saveAndFlush(
					Questionnaire.create(code, name, description, category, RespondentType.CAREGIVER, 18, 216));
		});
	}

	private QuestionLocalization buildLocalization(Question q, String lang, String text, String example) {
		String safeText = (text == null || text.isBlank()) ? q.getOriginalText() : text.trim();
		QuestionLocalization loc = QuestionLocalization.create(q, lang, safeText, LocalizationReviewStatus.APPROVED);
		loc.setVoiceReadableText(safeText);
		loc.setSimplifiedText(safeText);
		loc.setApprovedHelpText(example);
		loc.setExampleText(example);
		loc.setTranslationProvenance("NEURODETECT_V2_TRILINGUAL");
		loc.setTranslatedBy("CLINICAL_TRANSLATION_TEAM");
		loc.setReviewedBy("INSTITUTIONAL_REVIEW_BOARD");
		loc.setReviewedAt(Instant.now());
		loc.setClinicalApprovalReference("ND-V2-733-2026");
		return loc;
	}

	private String serializeAllowedOptionCodes(List<DatasetOption> options) {
		List<String> codes = options.stream().map(DatasetOption::code).toList();
		try {
			return objectMapper.writeValueAsString(codes);
		} catch (Exception ex) {
			return "[\"YES\",\"NO\",\"NOT_SURE\",\"NOT_APPLICABLE\"]";
		}
	}
}
