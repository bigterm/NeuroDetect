package in.neurodetect.assessment.questionbank;

import java.util.List;

import in.neurodetect.assessment.routing.QuestionReference;

public interface QuestionBankGateway {

	List<PublishedQuestionnaire> listPublishedQuestionnaires();

	List<PublishedQuestion> listPublishedQuestions(String questionnaireCode, int version, int limit);

	QuestionContent getQuestion(QuestionReference reference, String language);

	default List<AdaptivePoolQuestion> listAdaptivePool(String language, Integer ageMonths) {
		return List.of();
	}
}
