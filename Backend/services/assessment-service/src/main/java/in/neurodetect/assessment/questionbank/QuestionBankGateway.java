package in.neurodetect.assessment.questionbank;

import java.util.List;

import in.neurodetect.assessment.routing.QuestionReference;

public interface QuestionBankGateway {

	List<PublishedQuestionnaire> listPublishedQuestionnaires();

	QuestionContent getQuestion(QuestionReference reference, String language);
}
