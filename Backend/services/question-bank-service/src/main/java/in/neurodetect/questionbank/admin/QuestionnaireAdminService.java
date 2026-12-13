package in.neurodetect.questionbank.admin;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionDetail;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionnaireDetail;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionnaireSummary;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionnaireRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateVersionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.VersionSummary;
import in.neurodetect.questionbank.exception.ApiException;
import in.neurodetect.questionbank.question.ClinicalReviewStatus;
import in.neurodetect.questionbank.question.Question;
import in.neurodetect.questionbank.question.QuestionLocalization;
import in.neurodetect.questionbank.question.QuestionLocalizationRepository;
import in.neurodetect.questionbank.question.QuestionRepository;
import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class QuestionnaireAdminService {

	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;
	private final QuestionLocalizationRepository localizationRepository;

	public QuestionnaireAdminService(
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository,
			QuestionLocalizationRepository localizationRepository) {
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
		this.localizationRepository = localizationRepository;
	}

	@Transactional(readOnly = true)
	public List<AdminQuestionnaireSummary> listQuestionnaires() {
		return questionnaireRepository.findAll().stream()
				.sorted(Comparator.comparing(Questionnaire::getCode))
				.map(this::toSummary)
				.toList();
	}

	@Transactional(readOnly = true)
	public AdminQuestionnaireDetail getQuestionnaireDetail(UUID id) {
		Questionnaire q = findQuestionnaire(id);
		List<QuestionnaireVersion> versions = versionRepository.findByQuestionnaireOrderByVersionNumberDesc(q);
		List<VersionSummary> versionSummaries = versions.stream()
				.map(v -> new VersionSummary(
						v.getId(),
						v.getVersionNumber(),
						v.getStatus(),
						v.getPublishedAt(),
						v.getCreatedAt(),
						v.getNotes(),
						questionRepository.countByQuestionnaireVersion_Id(v.getId()),
						v.getScoringConfig()))
				.toList();

		return new AdminQuestionnaireDetail(
				q.getId(),
				q.getCode(),
				q.getName(),
				q.getDescription(),
				q.getCategory(),
				q.getRespondentType(),
				q.getMinimumAgeMonths(),
				q.getMaximumAgeMonths(),
				q.getCreatedAt(),
				q.getUpdatedAt(),
				versionSummaries);
	}

	public AdminQuestionnaireDetail createQuestionnaire(CreateQuestionnaireRequest req) {
		if (questionnaireRepository.findByCode(req.code()).isPresent()) {
			throw new ApiException(
					"DUPLICATE_QUESTIONNAIRE_CODE",
					"A questionnaire with code " + req.code() + " already exists.",
					HttpStatus.CONFLICT);
		}

		Questionnaire q = Questionnaire.create(
				req.code(),
				req.name(),
				req.description(),
				req.category(),
				req.respondentType(),
				req.minimumAgeMonths(),
				req.maximumAgeMonths());
		q = questionnaireRepository.save(q);

		QuestionnaireVersion v1 = QuestionnaireVersion.createDraft(
				q,
				1,
				req.initialNotes() != null ? req.initialNotes() : "Initial version draft");
		if (req.scoringConfig() != null) {
			v1.setScoringConfig(req.scoringConfig());
		}
		versionRepository.save(v1);

		return getQuestionnaireDetail(q.getId());
	}

	public AdminQuestionnaireDetail createVersion(UUID questionnaireId, CreateVersionRequest req) {
		Questionnaire q = findQuestionnaire(questionnaireId);
		List<QuestionnaireVersion> existing = versionRepository.findByQuestionnaireOrderByVersionNumberDesc(q);
		int nextVersionNumber = existing.isEmpty() ? 1 : existing.get(0).getVersionNumber() + 1;

		QuestionnaireVersion newVersion = QuestionnaireVersion.createDraft(
				q,
				nextVersionNumber,
				req.notes() != null ? req.notes() : "Draft version " + nextVersionNumber);
		if (req.scoringConfig() != null) {
			newVersion.setScoringConfig(req.scoringConfig());
		}
		newVersion = versionRepository.save(newVersion);

		if (req.copyFromPrevious() && !existing.isEmpty()) {
			QuestionnaireVersion prev = existing.get(0);
			List<Question> prevQuestions = questionRepository.findByQuestionnaireVersion_IdOrderByDisplayOrder(prev.getId());
			for (Question pq : prevQuestions) {
				Question copy = Question.create(
						newVersion,
						pq.getCanonicalQuestionId(),
						pq.getSourceQuestionNumber(),
						pq.getSourceDocument(),
						pq.getOriginalText(),
						pq.getSourceLanguage(),
						pq.getDisplayOrder(),
						pq.getPrimaryDomain(),
						pq.getResponseFormat(),
						ClinicalReviewStatus.APPROVED);
				copy.setQuestionType(pq.getQuestionType());
				copy.setAllowedResponses(pq.getAllowedResponses());
				copy.setBranchingRules(pq.getBranchingRules());
				copy.setScoringRules(pq.getScoringRules());
				copy.setRequired(pq.isRequired());
				questionRepository.save(copy);
			}
		}

		return getQuestionnaireDetail(q.getId());
	}

	@Transactional(readOnly = true)
	public List<AdminQuestionDetail> listVersionQuestions(UUID versionId) {
		List<Question> questions = questionRepository.findByQuestionnaireVersion_IdOrderByDisplayOrder(versionId);
		if (questions.isEmpty()) {
			return List.of();
		}
		List<UUID> questionIds = questions.stream().map(Question::getId).toList();
		Map<UUID, Map<String, QuestionLocalization>> byQuestionAndLang = localizationRepository.findByQuestion_IdIn(questionIds).stream()
				.collect(Collectors.groupingBy(
						loc -> loc.getQuestion().getId(),
						Collectors.toMap(QuestionLocalization::getLanguageCode, Function.identity(), (a, b) -> a)));

		return questions.stream()
				.map(q -> {
					Map<String, QuestionLocalization> locs = byQuestionAndLang.getOrDefault(q.getId(), Map.of());
					QuestionLocalization hiLoc = locs.get("hi");
					QuestionLocalization latnLoc = locs.get("hi-Latn");
					QuestionLocalization enLoc = locs.get("en");
					return new AdminQuestionDetail(
							q.getId(),
							q.getCanonicalQuestionId(),
							q.getSourceQuestionNumber(),
							q.getSourceDocument(),
							q.getOriginalText(),
							q.getSourceLanguage(),
							q.getDisplayOrder(),
							q.getPrimaryDomain(),
							q.getResponseFormat(),
							q.getQuestionType(),
							q.getAllowedResponses(),
							q.getBranchingRules(),
							q.getScoringRules(),
							q.isRequired(),
							q.getClinicalReviewStatus(),
							q.getCreatedAt(),
							hiLoc != null ? hiLoc.getLocalizedText() : null,
							latnLoc != null ? latnLoc.getLocalizedText() : null,
							hiLoc != null ? hiLoc.getVoiceReadableText() : (enLoc != null ? enLoc.getVoiceReadableText() : null),
							hiLoc != null ? hiLoc.getApprovedHelpText() : (enLoc != null ? enLoc.getApprovedHelpText() : null));
				})
				.toList();
	}

	public AdminQuestionDetail addQuestionToVersion(UUID versionId, CreateQuestionRequest req) {
		QuestionnaireVersion version = versionRepository.findById(versionId)
				.orElseThrow(() -> new ApiException("VERSION_NOT_FOUND", "Questionnaire version not found", HttpStatus.NOT_FOUND));

		if (version.getStatus() != QuestionnaireVersionStatus.DRAFT) {
			throw new ApiException(
					"IMMUTABLE_VERSION",
					"Questions can only be added to a draft version.",
					HttpStatus.BAD_REQUEST);
		}

		ClinicalReviewStatus status = req.autoApprove()
				? ClinicalReviewStatus.APPROVED
				: ClinicalReviewStatus.PENDING_REVIEW;

		Question question = Question.create(
				version,
				req.canonicalQuestionId(),
				req.sourceQuestionNumber() > 0 ? req.sourceQuestionNumber() : req.displayOrder(),
				req.sourceDocument() != null ? req.sourceDocument() : "ADMIN_PORTAL",
				req.originalText(),
				req.sourceLanguage() != null ? req.sourceLanguage() : "en",
				req.displayOrder(),
				req.primaryDomain(),
				req.responseFormat() != null ? req.responseFormat() : "CHOICE",
				status);

		if (req.questionType() != null) {
			question.setQuestionType(req.questionType());
		}
		if (req.allowedResponses() != null) {
			question.setAllowedResponses(req.allowedResponses());
		}
		if (req.branchingRules() != null) {
			question.setBranchingRules(req.branchingRules());
		}
		if (req.scoringRules() != null) {
			question.setScoringRules(req.scoringRules());
		}
		question.setRequired(req.required());

		question = questionRepository.save(question);
		return toQuestionDetail(question);
	}

	public AdminQuestionDetail approveQuestion(UUID versionId, UUID questionId) {
		Question question = questionRepository.findById(questionId)
				.orElseThrow(() -> new ApiException("QUESTION_NOT_FOUND", "Question not found", HttpStatus.NOT_FOUND));
		if (!question.getQuestionnaireVersion().getId().equals(versionId)) {
			throw new ApiException("MISMATCHED_VERSION", "Question does not belong to version", HttpStatus.BAD_REQUEST);
		}
		question.approve();
		question = questionRepository.save(question);
		return toQuestionDetail(question);
	}

	public AdminQuestionnaireDetail publishVersion(UUID questionnaireId, UUID versionId) {
		Questionnaire q = findQuestionnaire(questionnaireId);
		QuestionnaireVersion v = versionRepository.findById(versionId)
				.orElseThrow(() -> new ApiException("VERSION_NOT_FOUND", "Version not found", HttpStatus.NOT_FOUND));

		if (!v.getQuestionnaire().getId().equals(q.getId())) {
			throw new ApiException("MISMATCHED_QUESTIONNAIRE", "Version does not belong to questionnaire", HttpStatus.BAD_REQUEST);
		}

		if (v.getStatus() == QuestionnaireVersionStatus.PUBLISHED) {
			return getQuestionnaireDetail(questionnaireId);
		}

		// Approve any questions that are in PENDING_REVIEW before moving to review
		List<Question> questions = questionRepository.findByQuestionnaireVersion_IdOrderByDisplayOrder(versionId);
		if (questions.isEmpty()) {
			throw new ApiException("EMPTY_VERSION", "Cannot publish an empty questionnaire version.", HttpStatus.BAD_REQUEST);
		}
		for (Question question : questions) {
			if (question.getClinicalReviewStatus() != ClinicalReviewStatus.APPROVED) {
				question.approve();
				questionRepository.save(question);
			}
		}

		if (v.getStatus() == QuestionnaireVersionStatus.DRAFT) {
			v.moveToReview();
		}

		// Archive any currently published version of this questionnaire
		Optional<QuestionnaireVersion> currentPublished = versionRepository.findByQuestionnaireAndStatus(
				q, QuestionnaireVersionStatus.PUBLISHED);
		currentPublished.ifPresent(prevPub -> {
			prevPub.archive();
			versionRepository.save(prevPub);
		});

		v.publish(Instant.now());
		versionRepository.save(v);

		return getQuestionnaireDetail(questionnaireId);
	}

	public AdminQuestionnaireDetail archiveVersion(UUID questionnaireId, UUID versionId) {
		Questionnaire q = findQuestionnaire(questionnaireId);
		QuestionnaireVersion v = versionRepository.findById(versionId)
				.orElseThrow(() -> new ApiException("VERSION_NOT_FOUND", "Version not found", HttpStatus.NOT_FOUND));

		if (!v.getQuestionnaire().getId().equals(q.getId())) {
			throw new ApiException("MISMATCHED_QUESTIONNAIRE", "Version does not belong to questionnaire", HttpStatus.BAD_REQUEST);
		}

		v.archive();
		versionRepository.save(v);

		return getQuestionnaireDetail(questionnaireId);
	}

	private Questionnaire findQuestionnaire(UUID id) {
		return questionnaireRepository.findById(id)
				.orElseThrow(() -> new ApiException("QUESTIONNAIRE_NOT_FOUND", "Questionnaire not found", HttpStatus.NOT_FOUND));
	}

	private AdminQuestionnaireSummary toSummary(Questionnaire q) {
		List<QuestionnaireVersion> versions = versionRepository.findByQuestionnaireOrderByVersionNumberDesc(q);
		int latestVersion = versions.isEmpty() ? 0 : versions.get(0).getVersionNumber();
		QuestionnaireVersionStatus latestStatus = versions.isEmpty() ? null : versions.get(0).getStatus();
		Integer published = versions.stream()
				.filter(v -> v.getStatus() == QuestionnaireVersionStatus.PUBLISHED)
				.map(QuestionnaireVersion::getVersionNumber)
				.findFirst()
				.orElse(null);

		return new AdminQuestionnaireSummary(
				q.getId(),
				q.getCode(),
				q.getName(),
				q.getDescription(),
				q.getCategory(),
				q.getRespondentType(),
				q.getMinimumAgeMonths(),
				q.getMaximumAgeMonths(),
				latestVersion,
				latestStatus,
				published,
				q.getUpdatedAt());
	}

	private AdminQuestionDetail toQuestionDetail(Question q) {
		return new AdminQuestionDetail(
				q.getId(),
				q.getCanonicalQuestionId(),
				q.getSourceQuestionNumber(),
				q.getSourceDocument(),
				q.getOriginalText(),
				q.getSourceLanguage(),
				q.getDisplayOrder(),
				q.getPrimaryDomain(),
				q.getResponseFormat(),
				q.getQuestionType(),
				q.getAllowedResponses(),
				q.getBranchingRules(),
				q.getScoringRules(),
				q.isRequired(),
				q.getClinicalReviewStatus(),
				q.getCreatedAt());
	}
}
