package in.neurodetect.assessment.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.util.Set;

import in.neurodetect.assessment.questionbank.PublishedQuestionnaire;
import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.QuestionBankUnavailableException;
import in.neurodetect.assessment.questionbank.QuestionContent;
import in.neurodetect.assessment.questionbank.QuestionOption;
import in.neurodetect.assessment.routing.PolicyQuestion;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.routing.RoutingPolicy;
import in.neurodetect.assessment.routing.RoutingPolicyProvider;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class AssessmentTransactionRollbackIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private AssessmentService assessmentService;

	@Autowired
	private RoutingPolicyProvider policyProvider;

	@Autowired
	private AssessmentResponseRepository responseRepository;

	@Autowired
	private QuestionPresentationRepository presentationRepository;

	@Autowired
	private RoutingDecisionRepository decisionRepository;

	@MockitoBean
	private QuestionBankGateway questionBankGateway;

	@BeforeEach
	void configureAvailableQuestionBank() {
		RoutingPolicy policy = policyProvider.currentPolicy();
		when(questionBankGateway.listPublishedQuestionnaires()).thenReturn(policy.questions().stream()
				.map(PolicyQuestion::reference)
				.map(reference -> new PublishedQuestionnaire(
						reference.questionnaireCode(), reference.questionnaireVersion()))
				.distinct()
				.toList());
		when(questionBankGateway.getQuestion(any(QuestionReference.class), eq("en")))
				.thenAnswer(invocation -> content(invocation.getArgument(0)));
	}

	@Test
	void questionBankFailureRollsBackAnswerAndRoutingStateAtomically() {
		StartAssessmentResponse started = assessmentService.startAssessment(new StartAssessmentRequest(null));
		RoutingOutcomeResponse current = assessmentService.saveIntake(
				started.assessmentId(),
				new IntakeRequest(
						60,
						"Pune",
						36,
						Set.of(PresentingConcern.SOCIAL_COMMUNICATION),
						started.assessmentVersion()));
		long versionBeforeFailure = current.assessmentVersion();

		reset(questionBankGateway);
		when(questionBankGateway.getQuestion(any(QuestionReference.class), eq("en")))
				.thenAnswer(invocation -> {
					QuestionReference reference = invocation.getArgument(0);
					if ("DEV-COMMON-001".equals(reference.questionId())) {
						return content(reference);
					}
					throw new QuestionBankUnavailableException(
							"Synthetic test outage while selecting the next question",
							new IllegalStateException("test-only outage"));
				});

		assertThatThrownBy(() -> assessmentService.submitAnswer(
				started.assessmentId(),
				new AnswerSubmissionRequest(
						current.question().questionId(),
						current.question().questionnaireCode(),
						current.question().questionnaireVersion(),
						AnswerStatus.ANSWERED,
						"NO",
						null,
						AnswerSource.CAREGIVER_SELECTED,
						"rollback-answer-key",
						versionBeforeFailure)))
				.isInstanceOf(QuestionBankUnavailableException.class);

		AssessmentResponseView reloaded = assessmentService.getAssessment(started.assessmentId());
		assertThat(reloaded.assessmentVersion()).isEqualTo(versionBeforeFailure);
		assertThat(reloaded.currentQuestion().questionId()).isEqualTo("DEV-COMMON-001");
		assertThat(responseRepository.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(
				started.assessmentId())).isEmpty();
		assertThat(decisionRepository.findByAssessmentIdOrderByDecisionSequence(
				started.assessmentId())).hasSize(1);
		assertThat(presentationRepository.findByAssessmentIdOrderByPresentationSequence(
				started.assessmentId()))
				.singleElement()
				.extracting(QuestionPresentation::getPresentationStatus)
				.isEqualTo(PresentationStatus.PRESENTED);

		reset(questionBankGateway);
		configureAvailableQuestionBank();
		AnswerSubmissionResponse recovered = assessmentService.submitAnswer(
				started.assessmentId(),
				new AnswerSubmissionRequest(
						current.question().questionId(),
						current.question().questionnaireCode(),
						current.question().questionnaireVersion(),
						AnswerStatus.ANSWERED,
						"NO",
						null,
						AnswerSource.CAREGIVER_SELECTED,
						"rollback-answer-key",
						versionBeforeFailure));
		assertThat(recovered.routingOutcome().question().questionId()).isEqualTo("DEV-COMMON-002");
		assertThat(responseRepository.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(
				started.assessmentId())).hasSize(1);
	}

	private QuestionContent content(QuestionReference reference) {
		PolicyQuestion question = policyProvider.currentPolicy().question(reference.questionId());
		return new QuestionContent(
				reference,
				"en",
				"Synthetic rollback test question",
				question.responseSchema().responseFormat(),
				question.responseSchema().allowedValues().stream()
						.sorted()
						.map(code -> new QuestionOption(code, code + " (synthetic fixture)"))
						.toList(),
				"SYNTHETIC_TEST_ONLY");
	}
}
