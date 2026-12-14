package in.neurodetect.questionbank.admin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminOptionDto;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionMetrics;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionPage;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionRow;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.CreateAdminOptionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.CreateAdminQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.UpdateAdminQuestionRequest;
import in.neurodetect.questionbank.exception.ApiException;
import in.neurodetect.questionbank.question.ClinicalReviewStatus;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminQuestionService {

	private final QuestionRepository questionRepository;
	private final QuestionLocalizationRepository localizationRepository;
	private final QuestionOptionRepository optionRepository;
	private final QuestionOptionLocalizationRepository optionLocalizationRepository;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;

	public AdminQuestionService(
			QuestionRepository questionRepository,
			QuestionLocalizationRepository localizationRepository,
			QuestionOptionRepository optionRepository,
			QuestionOptionLocalizationRepository optionLocalizationRepository,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository) {
		this.questionRepository = questionRepository;
		this.localizationRepository = localizationRepository;
		this.optionRepository = optionRepository;
		this.optionLocalizationRepository = optionLocalizationRepository;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
	}

	@Transactional(readOnly = true)
	public AdminQuestionPage listQuestions(
			int page,
			int size,
			String search,
			String category,
			String domain,
			String status,
			String previewLanguage) {

		int safePage = Math.max(0, page);
		int safeSize = size <= 0 ? 25 : Math.min(100, size);
		Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by("displayOrder").ascending());

		Specification<Question> spec = buildSpecification(search, category, domain, status);
		Page<Question> questionPage = questionRepository.findAll(spec, pageable);

		List<Question> questions = questionPage.getContent();
		List<AdminQuestionRow> rows = mapToRows(questions, previewLanguage);

		AdminQuestionMetrics metrics = getMetrics();

		return new AdminQuestionPage(
				rows,
				questionPage.getTotalElements(),
				questionPage.getTotalPages(),
				safePage,
				safeSize,
				metrics);
	}

	@Transactional(readOnly = true)
	public AdminQuestionRow getQuestion(UUID id) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));
		List<AdminQuestionRow> rows = mapToRows(List.of(q), "en");
		return rows.get(0);
	}

	public AdminQuestionRow createQuestion(CreateAdminQuestionRequest req) {
		QuestionnaireCategory cat;
		String qnCode;
		try {
			String c = req.category().toUpperCase(Locale.ROOT).trim();
			if (c.equals("COMMON")) c = "COMBINED";
			cat = QuestionnaireCategory.valueOf(c);
			qnCode = switch (cat) {
				case ASD -> "CASST_ASD_PARENT";
				case ADHD -> "CASST_ADHD_PARENT";
				case COMBINED -> "CASST_COMBINED_PARENT";
			};
		} catch (Exception e) {
			throw new ApiException("INVALID_CATEGORY", "Category must be ASD, ADHD, or COMMON", HttpStatus.BAD_REQUEST);
		}

		Questionnaire qn = questionnaireRepository.findByCode(qnCode)
				.orElseThrow(() -> new ApiException("QUESTIONNAIRE_NOT_FOUND", "Instrument not found for category " + cat, HttpStatus.NOT_FOUND));

		List<QuestionnaireVersion> versions = versionRepository.findByQuestionnaireOrderByVersionNumberDesc(qn);
		if (versions.isEmpty()) {
			throw new ApiException("VERSION_NOT_FOUND", "No version available for questionnaire", HttpStatus.NOT_FOUND);
		}
		QuestionnaireVersion ver = versions.stream()
				.filter(v -> v.getStatus() == in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus.DRAFT)
				.findFirst()
				.orElseGet(() -> {
					QuestionnaireVersion latest = versions.get(0);
					int nextNum = latest.getVersionNumber() + 1;
					QuestionnaireVersion newDraft = QuestionnaireVersion.createDraft(qn, nextNum, "Draft revision " + nextNum);
					return versionRepository.save(newDraft);
				});

		int maxOrder = questionRepository.findByQuestionnaireVersion_IdOrderByDisplayOrder(ver.getId()).stream()
				.mapToInt(Question::getDisplayOrder)
				.max()
				.orElse(0);

		String prefix = switch (cat) {
			case ASD -> "ASD-";
			case ADHD -> "ADHD-";
			case COMBINED -> "COM-";
		};

		String canonicalId = req.canonicalQuestionId();
		if (canonicalId == null || canonicalId.isBlank()) {
			canonicalId = String.format("%s%03d", prefix, maxOrder + 1);
		}

		ClinicalReviewStatus revStatus = "PUBLISHED".equalsIgnoreCase(req.status())
				? ClinicalReviewStatus.APPROVED
				: ClinicalReviewStatus.DRAFT;

		Question question = Question.create(
				ver,
				canonicalId,
				maxOrder + 1,
				req.sourceDocument() != null ? req.sourceDocument() : "ADMIN_MANUAL",
				req.englishText(),
				"en",
				maxOrder + 1,
				req.primaryDomain() != null ? req.primaryDomain() : "General",
				"SINGLE_CHOICE",
				revStatus);

		question.setStatus(req.status() != null ? req.status().toUpperCase(Locale.ROOT) : "DRAFT");
		question.setSourcePage(req.sourcePage());
		question = questionRepository.save(question);

		// Save localizations
		saveLocalization(question, "en", req.englishText(), req.englishHelp());
		saveLocalization(question, "hi", req.hindiText() != null ? req.hindiText() : req.englishText(), req.hindiHelp());
		saveLocalization(question, "hi-Latn", req.hinglishText() != null ? req.hinglishText() : req.englishText(), req.hinglishHelp());

		// Save options
		saveOptions(question, req.options());

		return getQuestion(question.getId());
	}

	public AdminQuestionRow updateQuestion(UUID id, UpdateAdminQuestionRequest req) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));

		if (req.primaryDomain() != null) q.setPrimaryDomain(req.primaryDomain());
		if (req.sourcePage() != null) q.setSourcePage(req.sourcePage());
		if (req.englishText() != null) q.setOriginalText(req.englishText());
		if (req.status() != null) q.setStatus(req.status().toUpperCase(Locale.ROOT));

		q = questionRepository.save(q);

		// Update localizations
		saveLocalization(q, "en", req.englishText(), req.englishHelp());
		if (req.hindiText() != null) {
			saveLocalization(q, "hi", req.hindiText(), req.hindiHelp());
		}
		if (req.hinglishText() != null) {
			saveLocalization(q, "hi-Latn", req.hinglishText(), req.hinglishHelp());
		}

		// Update options if provided
		if (req.options() != null && !req.options().isEmpty()) {
			List<QuestionOption> existingOpts = optionRepository.findByQuestion_IdOrderByDisplayOrderAsc(q.getId());
			for (QuestionOption opt : existingOpts) {
				optionLocalizationRepository.deleteAll(optionLocalizationRepository.findByOption_Id(opt.getId()));
			}
			optionRepository.deleteAll(existingOpts);
			saveOptions(q, req.options());
		}

		return getQuestion(q.getId());
	}

	public AdminQuestionRow archiveQuestion(UUID id) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));
		q.setStatus("ARCHIVED");
		questionRepository.save(q);
		return getQuestion(id);
	}

	public AdminQuestionRow restoreQuestion(UUID id) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));
		q.setStatus("PUBLISHED");
		questionRepository.save(q);
		return getQuestion(id);
	}

	public void deleteQuestion(UUID id) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));

		if (!"DRAFT".equalsIgnoreCase(q.getStatus())) {
			throw new ApiException(
					"CANNOT_DELETE_NON_DRAFT",
					"Only unused draft questions can be deleted. Published or archived questions are protected for audit trail integrity.",
					HttpStatus.CONFLICT);
		}

		List<QuestionOption> options = optionRepository.findByQuestion_IdOrderByDisplayOrderAsc(q.getId());
		for (QuestionOption opt : options) {
			optionLocalizationRepository.deleteAll(optionLocalizationRepository.findByOption_Id(opt.getId()));
		}
		optionRepository.deleteAll(options);
		localizationRepository.deleteByQuestion_Id(q.getId());
		questionRepository.delete(q);
	}

	public AdminQuestionRow publishQuestion(UUID id) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));
		q.setStatus("PUBLISHED");
		q.approve();
		questionRepository.save(q);
		return getQuestion(id);
	}

	public AdminQuestionRow approveQuestion(UUID id, String reviewerId, String reviewerName, String comments) {
		Question q = questionRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found: " + id, HttpStatus.NOT_FOUND));
		q.approve();
		questionRepository.save(q);
		return getQuestion(id);
	}

	@Transactional(readOnly = true)
	public List<AdminQuestionRow> exportQuestions(String category, String language, String status) {
		Specification<Question> spec = buildSpecification(null, category, null, status);
		List<Question> questions = questionRepository.findAll(spec, Sort.by("displayOrder").ascending());
		return mapToRows(questions, language);
	}

	@Transactional(readOnly = true)
	public AdminQuestionMetrics getMetrics() {
		long total = questionRepository.countByQuestionnaireVersion_StatusNot(QuestionnaireVersionStatus.ARCHIVED);
		long asd = questionRepository.countByQuestionnaireVersion_Questionnaire_CategoryAndQuestionnaireVersion_StatusNot(
				QuestionnaireCategory.ASD, QuestionnaireVersionStatus.ARCHIVED);
		long adhd = questionRepository.countByQuestionnaireVersion_Questionnaire_CategoryAndQuestionnaireVersion_StatusNot(
				QuestionnaireCategory.ADHD, QuestionnaireVersionStatus.ARCHIVED);
		long common = questionRepository.countByQuestionnaireVersion_Questionnaire_CategoryAndQuestionnaireVersion_StatusNot(
				QuestionnaireCategory.COMBINED, QuestionnaireVersionStatus.ARCHIVED);
		long published = questionRepository.countByStatusAndQuestionnaireVersion_StatusNot(
				"PUBLISHED", QuestionnaireVersionStatus.ARCHIVED);
		long archived = questionRepository.countByStatusAndQuestionnaireVersion_StatusNot(
				"ARCHIVED", QuestionnaireVersionStatus.ARCHIVED);

		return new AdminQuestionMetrics(total, asd, adhd, common, published, archived);
	}

	private void saveLocalization(Question q, String lang, String text, String help) {
		if (text == null || text.isBlank()) return;
		Optional<QuestionLocalization> opt = localizationRepository.findByQuestion_IdAndLanguageCode(q.getId(), lang);
		QuestionLocalization loc;
		if (opt.isPresent()) {
			loc = opt.get();
			loc.setLocalizedText(text);
			if (help != null) loc.setApprovedHelpText(help);
		} else {
			loc = QuestionLocalization.create(q, lang, text, in.neurodetect.questionbank.question.LocalizationReviewStatus.APPROVED);
			if (help != null) loc.setApprovedHelpText(help);
			loc.setVoiceReadableText(text);
			loc.setSimplifiedText(text);
			loc.setTranslationProvenance("ADMIN_ENTRY");
			loc.setTranslatedBy("ADMIN");
			loc.setReviewedBy("ADMIN");
			loc.setClinicalApprovalReference("CASST-ADMIN-REV");
		}
		localizationRepository.save(loc);
	}

	private void saveOptions(Question q, List<CreateAdminOptionRequest> options) {
		if (options == null) return;
		int order = 1;
		for (CreateAdminOptionRequest optReq : options) {
			QuestionOption opt = new QuestionOption(
					q,
					optReq.code().toUpperCase(Locale.ROOT),
					optReq.order() > 0 ? optReq.order() : order,
					optReq.code().toUpperCase(Locale.ROOT),
					optReq.code().equalsIgnoreCase("YES") ? 1 : 0);
			opt = optionRepository.save(opt);

			String en = optReq.englishLabel() != null ? optReq.englishLabel() : optReq.code();
			String hi = optReq.hindiLabel() != null ? optReq.hindiLabel() : en;
			String latn = optReq.hinglishLabel() != null ? optReq.hinglishLabel() : en;

			optionLocalizationRepository.save(new QuestionOptionLocalization(opt, "en", en, en, "APPROVED"));
			optionLocalizationRepository.save(new QuestionOptionLocalization(opt, "hi", hi, hi, "APPROVED"));
			optionLocalizationRepository.save(new QuestionOptionLocalization(opt, "hi-Latn", latn, latn, "APPROVED"));
			order++;
		}
	}

	private Specification<Question> buildSpecification(String search, String category, String domain, String status) {
		return (root, query, cb) -> {
			List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();

			// Exclude superseded/archived questionnaire versions (e.g., v1 retained for historical assessments)
			predicates.add(cb.notEqual(root.join("questionnaireVersion").get("status"), QuestionnaireVersionStatus.ARCHIVED));

			// Category filter
			if (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL")) {
				if (category.equalsIgnoreCase("ARCHIVED")) {
					predicates.add(cb.equal(root.get("status"), "ARCHIVED"));
				} else {
					QuestionnaireCategory qCat = category.equalsIgnoreCase("COMMON")
							? QuestionnaireCategory.COMBINED
							: QuestionnaireCategory.valueOf(category.toUpperCase(Locale.ROOT));
					predicates.add(cb.equal(root.join("questionnaireVersion").join("questionnaire").get("category"), qCat));
					// Exclude archived by default if specific category chosen without explicit archived
					if (status == null || !status.equalsIgnoreCase("ARCHIVED")) {
						predicates.add(cb.notEqual(root.get("status"), "ARCHIVED"));
					}
				}
			}

			// Status filter
			if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
				predicates.add(cb.equal(cb.upper(root.get("status")), status.toUpperCase(Locale.ROOT)));
			}

			// Domain filter
			if (domain != null && !domain.isBlank() && !domain.equalsIgnoreCase("ALL")) {
				predicates.add(cb.equal(cb.lower(root.get("primaryDomain")), domain.toLowerCase(Locale.ROOT)));
			}

			// Search query
			if (search != null && !search.isBlank()) {
				String term = "%" + search.toLowerCase(Locale.ROOT).trim() + "%";
				predicates.add(cb.or(
						cb.like(cb.lower(root.get("canonicalQuestionId")), term),
						cb.like(cb.lower(root.get("canonicalAlias")), term),
						cb.like(cb.lower(root.get("originalText")), term),
						cb.like(cb.lower(root.get("primaryDomain")), term),
						cb.like(cb.lower(root.get("sourcePage")), term),
						cb.like(cb.lower(root.get("sourceDocument")), term)
				));
			}

			return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
		};
	}

	private List<AdminQuestionRow> mapToRows(List<Question> questions, String previewLanguage) {
		if (questions.isEmpty()) return List.of();

		List<UUID> qIds = questions.stream().map(Question::getId).toList();

		Map<UUID, Map<String, QuestionLocalization>> locsByQ = localizationRepository.findByQuestion_IdIn(qIds).stream()
				.collect(Collectors.groupingBy(
						loc -> loc.getQuestion().getId(),
						Collectors.toMap(QuestionLocalization::getLanguageCode, l -> l, (a, b) -> a)));

		List<QuestionOption> allOptions = optionRepository.findByQuestion_IdInOrderByDisplayOrderAsc(qIds);
		List<UUID> optionIds = allOptions.stream().map(QuestionOption::getId).toList();

		Map<UUID, Map<String, String>> optionLabelsByOpt = optionLocalizationRepository.findByOption_IdIn(optionIds).stream()
				.collect(Collectors.groupingBy(
						loc -> loc.getOption().getId(),
						Collectors.toMap(QuestionOptionLocalization::getLanguageCode, QuestionOptionLocalization::getDisplayLabel, (a, b) -> a)));

		Map<UUID, List<AdminOptionDto>> optionsByQ = new HashMap<>();
		for (QuestionOption opt : allOptions) {
			Map<String, String> labels = optionLabelsByOpt.getOrDefault(opt.getId(), Map.of());
			AdminOptionDto dto = new AdminOptionDto(
					opt.getStableOptionCode(),
					labels.getOrDefault("en", opt.getAnswerValue()),
					labels.getOrDefault("hi", opt.getAnswerValue()),
					labels.getOrDefault("hi-Latn", opt.getAnswerValue()),
					opt.getDisplayOrder(),
					opt.getSignalCategory(),
					opt.getScoringWeight());
			optionsByQ.computeIfAbsent(opt.getQuestion().getId(), k -> new ArrayList<>()).add(dto);
		}

		String lang = previewLanguage != null ? previewLanguage : "en";

		return questions.stream()
				.map(q -> {
					Map<String, QuestionLocalization> qLocs = locsByQ.getOrDefault(q.getId(), Map.of());
					QuestionLocalization en = qLocs.get("en");
					QuestionLocalization hi = qLocs.get("hi");
					QuestionLocalization latn = qLocs.get("hi-Latn");

					String englishText = en != null ? en.getLocalizedText() : q.getOriginalText();
					String hindiText = hi != null ? hi.getLocalizedText() : englishText;
					String hinglishText = latn != null ? latn.getLocalizedText() : englishText;

					String previewText = switch (lang) {
						case "hi" -> hindiText;
						case "hi-Latn" -> hinglishText;
						default -> englishText;
					};

					String approvedHelp = en != null && en.getApprovedHelpText() != null
							? en.getApprovedHelpText()
							: (hi != null ? hi.getApprovedHelpText() : null);

					List<AdminOptionDto> qOptions = optionsByQ.getOrDefault(q.getId(), List.of());

					String cat = q.getQuestionnaireVersion().getQuestionnaire().getCategory().name();
					if ("COMBINED".equalsIgnoreCase(cat)) {
						cat = "COMMON";
					}

					String exampleText = switch (lang) {
						case "hi" -> hi != null && hi.getExampleText() != null ? hi.getExampleText() : (en != null ? en.getExampleText() : null);
						case "hi-Latn" -> latn != null && latn.getExampleText() != null ? latn.getExampleText() : (en != null ? en.getExampleText() : null);
						default -> en != null ? en.getExampleText() : null;
					};

					return new AdminQuestionRow(
							q.getId(),
							q.getCanonicalQuestionId(),
							q.getCanonicalAlias(),
							cat,
							q.getPrimaryDomain(),
							q.getSourcePage(),
							q.getSourceDocument(),
							q.getDisplayOrder(),
							previewText,
							englishText,
							hindiText,
							hinglishText,
							approvedHelp,
							qOptions.size(),
							qOptions,
							q.getStatus(),
							q.getClinicalReviewStatus().name(),
							q.getCreatedAt(),
							q.getMinAgeMonths(),
							q.getMaxAgeMonths(),
							q.isDifferential(),
							q.isRedFlag(),
							q.isMedicalRuleOut(),
							q.getSettingContext(),
							q.getInformationWeight(),
							exampleText);
				})
				.toList();
	}
}
