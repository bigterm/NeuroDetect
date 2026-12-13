package in.neurodetect.assessment.routing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.questionbank.PublishedQuestion;
import in.neurodetect.assessment.questionbank.PublishedQuestionnaire;
import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.QuestionContent;
import in.neurodetect.assessment.questionbank.QuestionOption;
import org.junit.jupiter.api.Test;

class QuestionBankRoutingPolicyProviderTests {

	@Test
	void buildsThePublishedSequenceFromQuestionBankAndPrioritizesSelectedConcerns() {
		QuestionBankGateway gateway = new QuestionBankGateway() {
			@Override
			public List<PublishedQuestionnaire> listPublishedQuestionnaires() {
				return List.of(new PublishedQuestionnaire("CASST_COMBINED_PARENT", 3));
			}

			@Override
			public List<PublishedQuestion> listPublishedQuestions(String code, int version, int limit) {
				assertThat(code).isEqualTo("CASST_COMBINED_PARENT");
				assertThat(version).isEqualTo(3);
				assertThat(limit).isEqualTo(15);
				return List.of(
						new PublishedQuestion("COM-A-001", 10, "INATTENTION", "SINGLE_CHOICE"),
						new PublishedQuestion("COM-A-002", 20, "HYPERACTIVITY", "SINGLE_CHOICE"),
						new PublishedQuestion("COM-A-003", 30, "DEVELOPMENTAL_HISTORY", "SINGLE_CHOICE"));
			}

			@Override
			public QuestionContent getQuestion(QuestionReference reference, String language) {
				return new QuestionContent(
						reference,
						language,
						"Published question " + reference.questionId(),
						"SINGLE_CHOICE",
						List.of(new QuestionOption("YES", "Yes"), new QuestionOption("NO", "No")),
						"PUBLISHED");
			}
		};
		QuestionBankRoutingPolicyProvider provider = new QuestionBankRoutingPolicyProvider(gateway);
		RoutingPolicy policy = provider.currentPolicy("CASST_COMBINED_PARENT");

		assertThat(policy.questions())
				.extracting(question -> question.reference().questionId())
				.containsExactly("COM-A-001", "COM-A-002", "COM-A-003");

		RoutingResult result = new AdaptiveRuleEngine().decide(
				new AssessmentRoutingContext(
						UUID.randomUUID(),
						60,
						Set.of(PresentingConcern.HYPERACTIVITY_IMPULSIVITY),
						Map.of(
								"COM-A-003",
								new RoutingAnswer(AnswerStatus.ANSWERED, "NO"))),
				policy);
		assertThat(result.selectedQuestion().questionId()).isEqualTo("COM-A-002");
	}
}
