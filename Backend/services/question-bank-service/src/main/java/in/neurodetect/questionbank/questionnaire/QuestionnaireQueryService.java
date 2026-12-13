package in.neurodetect.questionbank.questionnaire;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import in.neurodetect.questionbank.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QuestionnaireQueryService {

	private static final Pattern VALID_CODE = Pattern.compile("[A-Z][A-Z0-9_]{2,63}");

	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository questionnaireVersionRepository;

	public QuestionnaireQueryService(
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository questionnaireVersionRepository) {
		this.questionnaireRepository = questionnaireRepository;
		this.questionnaireVersionRepository = questionnaireVersionRepository;
	}

	public List<QuestionnaireSummaryResponse> listPublished() {
		return questionnaireVersionRepository
				.findAllWithQuestionnaireByStatus(QuestionnaireVersionStatus.PUBLISHED)
				.stream()
				.map(version -> new QuestionnaireSummaryResponse(
						version.getQuestionnaire().getId(),
						version.getQuestionnaire().getCode(),
						version.getQuestionnaire().getName(),
						version.getQuestionnaire().getDescription(),
						version.getQuestionnaire().getCategory(),
						version.getQuestionnaire().getMinimumAgeMonths(),
						version.getQuestionnaire().getMaximumAgeMonths(),
						version.getVersionNumber()))
				.toList();
	}

	public QuestionnaireMetadataResponse getMetadata(String identifier) {
		Questionnaire questionnaire = findByIdentifier(identifier);
		Integer publishedVersion = questionnaireVersionRepository
				.findByQuestionnaireAndStatus(questionnaire, QuestionnaireVersionStatus.PUBLISHED)
				.map(QuestionnaireVersion::getVersionNumber)
				.orElse(null);
		return new QuestionnaireMetadataResponse(
				questionnaire.getId(),
				questionnaire.getCode(),
				questionnaire.getName(),
				questionnaire.getDescription(),
				questionnaire.getCategory(),
				questionnaire.getRespondentType(),
				questionnaire.getMinimumAgeMonths(),
				questionnaire.getMaximumAgeMonths(),
				publishedVersion);
	}

	public Questionnaire findByIdentifier(String identifier) {
		if (identifier == null || identifier.isBlank()) {
			throw new ApiException(
					"INVALID_QUESTIONNAIRE_IDENTIFIER",
					"Identifier cannot be empty.",
					HttpStatus.BAD_REQUEST);
		}
		try {
			UUID uuid = UUID.fromString(identifier.trim());
			return questionnaireRepository.findById(uuid)
					.orElseThrow(() -> new ApiException(
							"QUESTIONNAIRE_NOT_FOUND",
							"The requested questionnaire was not found.",
							HttpStatus.NOT_FOUND));
		}
		catch (IllegalArgumentException ignored) {
			return findQuestionnaire(identifier.trim());
		}
	}

	public Questionnaire findQuestionnaire(String code) {
		validateCode(code);
		return questionnaireRepository.findByCode(code)
				.orElseThrow(() -> new ApiException(
						"QUESTIONNAIRE_NOT_FOUND",
						"The requested questionnaire was not found.",
						HttpStatus.NOT_FOUND));
	}

	public static void validateCode(String code) {
		if (code == null || !VALID_CODE.matcher(code).matches()) {
			throw new ApiException(
					"INVALID_QUESTIONNAIRE_CODE",
					"The questionnaire code is invalid.",
					HttpStatus.BAD_REQUEST);
		}
	}
}
