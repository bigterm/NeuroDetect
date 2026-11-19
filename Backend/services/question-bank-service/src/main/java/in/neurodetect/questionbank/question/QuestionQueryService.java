package in.neurodetect.questionbank.question;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import in.neurodetect.questionbank.exception.ApiException;
import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireQueryService;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QuestionQueryService {

	private static final Pattern VALID_QUESTION_ID = Pattern.compile("[A-Z][A-Z0-9-]{2,63}");
	private static final int MAX_PAGE_SIZE = 100;

	private final QuestionnaireQueryService questionnaireQueryService;
	private final QuestionnaireVersionRepository questionnaireVersionRepository;
	private final QuestionRepository questionRepository;
	private final QuestionLocalizationRepository localizationRepository;

	public QuestionQueryService(
			QuestionnaireQueryService questionnaireQueryService,
			QuestionnaireVersionRepository questionnaireVersionRepository,
			QuestionRepository questionRepository,
			QuestionLocalizationRepository localizationRepository) {
		this.questionnaireQueryService = questionnaireQueryService;
		this.questionnaireVersionRepository = questionnaireVersionRepository;
		this.questionRepository = questionRepository;
		this.localizationRepository = localizationRepository;
	}

	public QuestionPageResponse getPublishedQuestions(
			String questionnaireCode,
			int versionNumber,
			String requestedLanguage,
			int pageNumber,
			int pageSize) {
		QuestionnaireQueryService.validateCode(questionnaireCode);
		validatePagination(pageNumber, pageSize);
		SupportedLanguage language = SupportedLanguage.fromCode(requestedLanguage);
		Questionnaire questionnaire = questionnaireQueryService.findQuestionnaire(questionnaireCode);
		QuestionnaireVersion version = findVersion(questionnaire, versionNumber);
		ensurePublished(questionnaire, version);

		Page<Question> page = questionRepository.findByQuestionnaireVersion_IdAndClinicalReviewStatus(
				version.getId(),
				ClinicalReviewStatus.APPROVED,
				pageRequest(pageNumber, pageSize));
		Map<UUID, String> localizedText = resolveLocalizedText(version, page.getContent(), language, page.getTotalElements());

		List<QuestionResponse> questions = page.getContent().stream()
				.map(question -> toQuestionResponse(question, localizedText.get(question.getId())))
				.toList();
		return new QuestionPageResponse(
				questionnaireCode,
				versionNumber,
				language.code(),
				pageNumber,
				pageSize,
				page.getTotalElements(),
				page.getTotalPages(),
				questions);
	}

	public QuestionDetailResponse getPublishedQuestion(String canonicalQuestionId, String requestedLanguage) {
		validateQuestionId(canonicalQuestionId);
		SupportedLanguage language = SupportedLanguage.fromCode(requestedLanguage);
		List<Question> matches = questionRepository.findPublishedByCanonicalQuestionId(
				canonicalQuestionId,
				ClinicalReviewStatus.APPROVED,
				QuestionnaireVersionStatus.PUBLISHED);
		if (matches.isEmpty()) {
			throw new ApiException(
					"QUESTION_NOT_FOUND",
					"The requested question was not found in a published questionnaire version.",
					HttpStatus.NOT_FOUND);
		}
		if (matches.size() > 1) {
			throw new IllegalStateException("A canonical question ID resolves to multiple published versions");
		}

		Question question = matches.getFirst();
		String text = question.getOriginalText();
		if (!language.isEnglish()) {
			text = localizationRepository
					.findByQuestion_IdAndLanguageCodeAndReviewStatus(
							question.getId(),
							language.code(),
							LocalizationReviewStatus.APPROVED)
					.map(QuestionLocalization::getLocalizedText)
					.orElseThrow(() -> translationUnavailable(language));
		}

		QuestionnaireVersion version = question.getQuestionnaireVersion();
		return new QuestionDetailResponse(
				version.getQuestionnaire().getCode(),
				version.getVersionNumber(),
				language.code(),
				question.getCanonicalQuestionId(),
				question.getSourceQuestionNumber(),
				text,
				question.getResponseFormat(),
				question.getClinicalReviewStatus());
	}

	public QuestionContractResponse getAuthorizedVersionedQuestion(
			String questionnaireCode,
			int versionNumber,
			String canonicalQuestionId,
			String requestedLanguage) {
		QuestionnaireQueryService.validateCode(questionnaireCode);
		validateQuestionId(canonicalQuestionId);
		SupportedLanguage language = SupportedLanguage.fromCode(requestedLanguage);
		Questionnaire questionnaire = questionnaireQueryService.findQuestionnaire(questionnaireCode);
		QuestionnaireVersion version = findVersion(questionnaire, versionNumber);
		if (version.getStatus() != QuestionnaireVersionStatus.PUBLISHED
				&& version.getStatus() != QuestionnaireVersionStatus.ARCHIVED) {
			throw new ApiException(
					"CONTENT_NOT_APPROVED",
					"The requested questionnaire content is not approved for assessment use.",
					HttpStatus.CONFLICT);
		}

		Question question = questionRepository
				.findByQuestionnaireVersion_IdAndCanonicalQuestionIdAndClinicalReviewStatus(
						version.getId(),
						canonicalQuestionId,
						ClinicalReviewStatus.APPROVED)
				.orElseThrow(() -> new ApiException(
						"QUESTION_NOT_FOUND",
						"The requested approved question was not found in the pinned questionnaire version.",
						HttpStatus.NOT_FOUND));
		String text = resolveQuestionText(question, language);
		return new QuestionContractResponse(
				questionnaireCode,
				versionNumber,
				language.code(),
				question.getCanonicalQuestionId(),
				question.getSourceQuestionNumber(),
				text,
				question.getResponseFormat(),
				List.of(),
				version.getStatus().name(),
				question.getClinicalReviewStatus());
	}

	public DevelopmentQuestionPageResponse getDevelopmentPreview(
			String questionnaireCode,
			int versionNumber,
			int pageNumber,
			int pageSize) {
		QuestionnaireQueryService.validateCode(questionnaireCode);
		validatePagination(pageNumber, pageSize);
		Questionnaire questionnaire = questionnaireQueryService.findQuestionnaire(questionnaireCode);
		QuestionnaireVersion version = findVersion(questionnaire, versionNumber);
		Page<Question> page = questionRepository.findByQuestionnaireVersion_Id(
				version.getId(),
				pageRequest(pageNumber, pageSize));
		List<QuestionResponse> questions = page.getContent().stream()
				.map(question -> toQuestionResponse(question, question.getOriginalText()))
				.toList();
		return new DevelopmentQuestionPageResponse(
				true,
				questionnaireCode,
				versionNumber,
				version.getStatus(),
				"en",
				pageNumber,
				pageSize,
				page.getTotalElements(),
				page.getTotalPages(),
				questions);
	}

	private QuestionnaireVersion findVersion(Questionnaire questionnaire, int versionNumber) {
		if (versionNumber < 1) {
			throw new ApiException(
					"QUESTIONNAIRE_VERSION_NOT_FOUND",
					"The requested questionnaire version was not found.",
					HttpStatus.NOT_FOUND);
		}
		return questionnaireVersionRepository.findByQuestionnaireAndVersionNumber(questionnaire, versionNumber)
				.orElseThrow(() -> new ApiException(
						"QUESTIONNAIRE_VERSION_NOT_FOUND",
						"The requested questionnaire version was not found.",
						HttpStatus.NOT_FOUND));
	}

	private String resolveQuestionText(Question question, SupportedLanguage language) {
		if (language.isEnglish()) {
			return question.getOriginalText();
		}
		return localizationRepository
				.findByQuestion_IdAndLanguageCodeAndReviewStatus(
						question.getId(),
						language.code(),
						LocalizationReviewStatus.APPROVED)
				.map(QuestionLocalization::getLocalizedText)
				.orElseThrow(() -> translationUnavailable(language));
	}

	private void ensurePublished(Questionnaire questionnaire, QuestionnaireVersion version) {
		if (version.getStatus() == QuestionnaireVersionStatus.PUBLISHED) {
			return;
		}
		boolean anyPublished = questionnaireVersionRepository
				.findByQuestionnaireAndStatus(questionnaire, QuestionnaireVersionStatus.PUBLISHED)
				.isPresent();
		if (!anyPublished) {
			throw new ApiException(
					"NO_PUBLISHED_VERSION",
					"This questionnaire does not have a published version.",
					HttpStatus.CONFLICT);
		}
		throw new ApiException(
				"VERSION_NOT_PUBLISHED",
				"The requested questionnaire version is not published.",
				HttpStatus.CONFLICT);
	}

	private Map<UUID, String> resolveLocalizedText(
			QuestionnaireVersion version,
			List<Question> questions,
			SupportedLanguage language,
			long approvedQuestionCount) {
		if (language.isEnglish()) {
			return questions.stream().collect(Collectors.toMap(Question::getId, Question::getOriginalText));
		}

		long approvedLocalizationCount = localizationRepository.countApprovedForVersion(
				version.getId(),
				language.code(),
				ClinicalReviewStatus.APPROVED,
				LocalizationReviewStatus.APPROVED);
		if (approvedLocalizationCount != approvedQuestionCount) {
			throw translationUnavailable(language);
		}
		if (questions.isEmpty()) {
			return Map.of();
		}
		return localizationRepository.findApprovedForQuestions(
					questions.stream().map(Question::getId).toList(),
					language.code(),
					LocalizationReviewStatus.APPROVED)
				.stream()
				.collect(Collectors.toMap(
						localization -> localization.getQuestion().getId(),
						QuestionLocalization::getLocalizedText));
	}

	private QuestionResponse toQuestionResponse(Question question, String text) {
		return new QuestionResponse(
				question.getCanonicalQuestionId(),
				question.getSourceQuestionNumber(),
				text,
				question.getResponseFormat(),
				question.getClinicalReviewStatus());
	}

	private ApiException translationUnavailable(SupportedLanguage language) {
		return new ApiException(
				"TRANSLATION_UNAVAILABLE",
				"An approved " + language.code() + " translation is unavailable.",
				HttpStatus.NOT_FOUND);
	}

	private void validateQuestionId(String canonicalQuestionId) {
		if (canonicalQuestionId == null || !VALID_QUESTION_ID.matcher(canonicalQuestionId).matches()) {
			throw new ApiException(
					"INVALID_QUESTION_ID",
					"The canonical question ID is invalid.",
					HttpStatus.BAD_REQUEST);
		}
	}

	private void validatePagination(int pageNumber, int pageSize) {
		if (pageNumber < 0 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
			throw new ApiException(
					"INVALID_PAGINATION",
					"Page must be zero or greater and size must be between 1 and 100.",
					HttpStatus.BAD_REQUEST);
		}
	}

	private PageRequest pageRequest(int pageNumber, int pageSize) {
		return PageRequest.of(pageNumber, pageSize, Sort.by(Sort.Direction.ASC, "displayOrder"));
	}
}
