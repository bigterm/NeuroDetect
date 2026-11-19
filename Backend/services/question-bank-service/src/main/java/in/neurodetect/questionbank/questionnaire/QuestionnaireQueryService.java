package in.neurodetect.questionbank.questionnaire;

import java.util.List;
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
						version.getQuestionnaire().getCode(),
						version.getQuestionnaire().getName(),
						version.getQuestionnaire().getCategory(),
						version.getVersionNumber()))
				.toList();
	}

	public QuestionnaireMetadataResponse getMetadata(String code) {
		validateCode(code);
		Questionnaire questionnaire = findQuestionnaire(code);
		Integer publishedVersion = questionnaireVersionRepository
				.findByQuestionnaireAndStatus(questionnaire, QuestionnaireVersionStatus.PUBLISHED)
				.map(QuestionnaireVersion::getVersionNumber)
				.orElse(null);
		return new QuestionnaireMetadataResponse(
				questionnaire.getCode(),
				questionnaire.getName(),
				questionnaire.getCategory(),
				questionnaire.getRespondentType(),
				publishedVersion);
	}

	public Questionnaire findQuestionnaire(String code) {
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
