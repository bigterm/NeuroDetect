package in.neurodetect.assessment.questionbank;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.neurodetect.assessment.routing.PolicyQuestion;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.routing.SyntheticRoutingPolicyProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("(local | test) & !integration & !production")
public class SyntheticQuestionBankGateway implements QuestionBankGateway {

	private final Map<String, PolicyQuestion> questions;

	public SyntheticQuestionBankGateway(SyntheticRoutingPolicyProvider policyProvider) {
		this.questions = policyProvider.currentPolicy().questions().stream()
				.collect(Collectors.toUnmodifiableMap(
						question -> question.reference().questionId(),
						Function.identity()));
	}

	@Override
	public List<PublishedQuestionnaire> listPublishedQuestionnaires() {
		return questions.values().stream()
				.map(PolicyQuestion::reference)
				.map(reference -> new PublishedQuestionnaire(
						reference.questionnaireCode(),
						reference.questionnaireVersion()))
				.distinct()
				.sorted(Comparator.comparing(PublishedQuestionnaire::code))
				.toList();
	}

	@Override
	public QuestionContent getQuestion(QuestionReference reference, String language) {
		if (!"en".equals(language)) {
			throw new InvalidQuestionContentException(
					"TRANSLATION_UNAVAILABLE",
					"The synthetic development fixture is available only in English");
		}
		PolicyQuestion policyQuestion = questions.get(reference.questionId());
		if (policyQuestion == null || !policyQuestion.reference().equals(reference)) {
			throw new InvalidQuestionContentException(
					"QUESTION_NOT_FOUND",
					"The synthetic question fixture was not found");
		}
		return new QuestionContent(
				reference,
				"en",
				textFor(reference.questionId()),
				policyQuestion.responseSchema().responseFormat(),
				policyQuestion.responseSchema().allowedValues().stream()
						.sorted()
						.map(code -> new QuestionOption(code, code + " (synthetic fixture)"))
						.toList(),
				"SYNTHETIC_TEST_ONLY");
	}

	private String textFor(String questionId) {
		return switch (questionId) {
			case "DEV-COMMON-001" -> "Synthetic development fixture only: confirm the general context item.";
			case "DEV-COMMON-002" -> "Synthetic development fixture only: confirm the functional-context item.";
			case "DEV-SAFETY-001" -> "Synthetic development fixture only: activate the test escalation path?";
			case "DEV-ASD-001" -> "Synthetic development fixture only: activate the social-communication branch?";
			case "DEV-ADHD-001" -> "Synthetic development fixture only: activate the attention branch?";
			case "DEV-AGE-001" -> "Synthetic development fixture only: answer the age-eligibility test item.";
			case "DEV-ASD-002" -> "Synthetic development fixture only: ASD-domain follow-up.";
			case "DEV-ADHD-002" -> "Synthetic development fixture only: ADHD-domain follow-up.";
			case "DEV-COMBINED-001" -> "Synthetic development fixture only: combined-domain follow-up.";
			default -> throw new InvalidQuestionContentException(
					"QUESTION_NOT_FOUND",
					"The synthetic question fixture was not found");
		};
	}
}
