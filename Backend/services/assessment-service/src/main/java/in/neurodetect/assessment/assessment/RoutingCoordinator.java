package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.neurodetect.assessment.exception.ApiException;
import in.neurodetect.assessment.questionbank.InvalidQuestionContentException;
import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.QuestionContent;
import in.neurodetect.assessment.questionbank.QuestionOption;
import in.neurodetect.assessment.routing.AdaptiveBeliefState;
import in.neurodetect.assessment.routing.AdaptiveRuleEngine;
import in.neurodetect.assessment.routing.AssessmentRoutingContext;
import in.neurodetect.assessment.routing.CoverageResult;
import in.neurodetect.assessment.routing.DecisionType;
import in.neurodetect.assessment.routing.PolicyQuestion;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.routing.RoutingAnswer;
import in.neurodetect.assessment.routing.RoutingPolicy;
import in.neurodetect.assessment.routing.RoutingPolicyProvider;
import in.neurodetect.assessment.routing.RoutingResult;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;

@Component
class RoutingCoordinator {

	private static final String DEFAULT_LANGUAGE = "en";

	private final RoutingPolicyProvider policyProvider;
	private final AdaptiveRuleEngine ruleEngine;
	private final QuestionBankGateway questionBankGateway;
	private final AssessmentRepository assessmentRepository;
	private final AssessmentResponseRepository responseRepository;
	private final RoutingDecisionRepository decisionRepository;
	private final QuestionPresentationRepository presentationRepository;
	private final AssessmentDomainCoverageRepository coverageRepository;
	private final AssessmentStateHistoryRepository stateHistoryRepository;
	private final EntityManager entityManager;

	RoutingCoordinator(
			RoutingPolicyProvider policyProvider,
			AdaptiveRuleEngine ruleEngine,
			QuestionBankGateway questionBankGateway,
			AssessmentRepository assessmentRepository,
			AssessmentResponseRepository responseRepository,
			RoutingDecisionRepository decisionRepository,
			QuestionPresentationRepository presentationRepository,
			AssessmentDomainCoverageRepository coverageRepository,
			AssessmentStateHistoryRepository stateHistoryRepository,
			EntityManager entityManager) {
		this.policyProvider = policyProvider;
		this.ruleEngine = ruleEngine;
		this.questionBankGateway = questionBankGateway;
		this.assessmentRepository = assessmentRepository;
		this.responseRepository = responseRepository;
		this.decisionRepository = decisionRepository;
		this.presentationRepository = presentationRepository;
		this.coverageRepository = coverageRepository;
		this.stateHistoryRepository = stateHistoryRepository;
		this.entityManager = entityManager;
	}

	RoutingOutcomeResponse route(Assessment assessment, UUID triggeringResponseRevisionId) {
		RoutingPolicy policy = pinnedPolicy(assessment);
		AssessmentRoutingContext context = routingContext(assessment);
		RoutingResult result = ruleEngine.decide(context, policy);
		Instant now = Instant.now();
		QuestionContent selectedContent = validateSelectedContent(assessment, policy, result);

		RoutingDecision decision = RoutingDecision.create(
				assessment.getId(),
				decisionRepository.findMaximumSequence(assessment.getId()) + 1,
				policy.policyId(),
				policy.version(),
				result.decisionType(),
				result.selectedQuestion(),
				triggeringResponseRevisionId,
				result.explanationCode(),
				now);
		decisionRepository.saveAndFlush(decision);

		if (result.selectedQuestion() != null) {
			selectQuestion(assessment, result.selectedQuestion(), decision.getId(), now);
		}
		else {
			assessment.clearCurrentQuestion();
		}

		updateCoverage(assessment.getId(), ruleEngine.calculateCoverage(context, policy), now);
		transitionTo(assessment, targetStatus(result.decisionType()), result.explanationCode(), now);
		assessmentRepository.saveAndFlush(assessment);
		entityManager.refresh(assessment);

		return outcome(assessment, result, selectedContent);
	}

	RoutingOutcomeResponse currentOutcome(Assessment assessment) {
		return currentOutcome(assessment, DEFAULT_LANGUAGE);
	}

	RoutingOutcomeResponse currentOutcome(Assessment assessment, String language) {
		String safeLang = (language == null || language.isBlank()) ? DEFAULT_LANGUAGE : language.trim();
		RoutingDecision decision = decisionRepository
				.findFirstByAssessmentIdOrderByDecisionSequenceDesc(assessment.getId())
				.orElseThrow(() -> new ApiException(
						"INTAKE_REQUIRED",
						"Intake information must be completed before a question is available.",
						HttpStatus.CONFLICT));
		QuestionReference selectedQuestion = decision.getSelectedQuestionReference();
		QuestionContent content = selectedQuestion == null
				? null
				: questionBankGateway.getQuestion(selectedQuestion, safeLang);
		RoutingResult result = new RoutingResult(
				decision.getDecisionType(),
				selectedQuestion,
				decision.getExplanationCode());
		return outcome(assessment, result, content);
	}

	AdaptiveBeliefState adaptiveState(Assessment assessment) {
		RoutingPolicy policy = pinnedPolicy(assessment);
		AssessmentRoutingContext context = routingContext(assessment);
		return ruleEngine.evaluateAdaptiveBelief(context, policy);
	}

	RoutingPolicy pinnedPolicy(Assessment assessment) {
		RoutingPolicy policy = policyProvider.getPolicy(
				assessment.getPinnedPolicyId(),
				assessment.getPinnedPolicyVersion());
		if (policy.status() != assessment.getClinicalPolicyStatus()) {
			throw new IllegalStateException("The pinned policy status does not match the assessment");
		}
		return policy;
	}

	void transitionTo(Assessment assessment, AssessmentStatus target, String reasonCode, Instant changedAt) {
		AssessmentStatus previous = assessment.getStatus();
		if (previous == target) {
			return;
		}
		assessment.changeStatus(target);
		recordState(assessment.getId(), previous.name(), target.name(), reasonCode, changedAt);
	}

	void recordState(
			UUID assessmentId,
			String fromStatus,
			String toStatus,
			String reasonCode,
			Instant changedAt) {
		stateHistoryRepository.save(AssessmentStateHistory.create(
				assessmentId,
				stateHistoryRepository.findMaximumSequence(assessmentId) + 1,
				fromStatus,
				toStatus,
				reasonCode,
				changedAt));
	}

	AssessmentRoutingContext routingContext(Assessment assessment) {
		Map<String, RoutingAnswer> answers = responseRepository
				.findByAssessmentIdAndRecordStatusOrderByAnsweredAtAscRevisionNumberAsc(
						assessment.getId(),
						ResponseRecordStatus.ACTIVE)
				.stream()
				.collect(Collectors.toMap(
						AssessmentResponse::getQuestionId,
						response -> new RoutingAnswer(
								response.getAnswerStatus(),
								response.getNormalizedAnswer()),
						(first, second) -> second));
		return new AssessmentRoutingContext(
				assessment.getId(),
				assessment.getAgeMonths(),
				assessment.getPresentingConcerns(),
				Map.copyOf(answers));
	}

	private QuestionContent validateSelectedContent(
			Assessment assessment,
			RoutingPolicy policy,
			RoutingResult result) {
		if (result.selectedQuestion() == null) {
			return null;
		}
		QuestionReference reference = result.selectedQuestion();
		Integer pinnedVersion = assessment.getQuestionnaireVersions().get(reference.questionnaireCode());
		if (pinnedVersion == null || pinnedVersion != reference.questionnaireVersion()) {
			throw new InvalidQuestionContentException(
					"INCORRECT_QUESTION_VERSION",
					"The selected question does not match the assessment's pinned questionnaire version");
		}
		PolicyQuestion policyQuestion = policy.question(reference.questionId());
		QuestionContent content = questionBankGateway.getQuestion(reference, DEFAULT_LANGUAGE);
		if (!policyQuestion.responseSchema().responseFormat().equals(content.responseFormat())) {
			throw new InvalidQuestionContentException(
					"INVALID_RESPONSE_SCHEMA",
					"Question Bank response metadata does not match the pinned policy");
		}
		var optionCodes = content.options().stream()
				.map(QuestionOption::code)
				.collect(Collectors.toUnmodifiableSet());
		if (!policyQuestion.responseSchema().allowedValues().equals(optionCodes)) {
			throw new InvalidQuestionContentException(
					"INVALID_RESPONSE_SCHEMA",
					"Question Bank response options do not match the pinned policy");
		}
		return content;
	}

	private void selectQuestion(
			Assessment assessment,
			QuestionReference question,
			UUID routingDecisionId,
			Instant presentedAt) {
		QuestionPresentation presentation = presentationRepository
				.findByAssessmentIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersion(
						assessment.getId(),
						question.questionId(),
						question.questionnaireCode(),
						question.questionnaireVersion())
				.orElse(null);
		if (presentation == null) {
			presentation = QuestionPresentation.create(
					assessment.getId(),
					question,
					presentationRepository.findMaximumSequence(assessment.getId()) + 1,
					routingDecisionId,
					presentedAt);
			presentationRepository.save(presentation);
		}
		else if (presentation.getPresentationStatus() == PresentationStatus.INVALIDATED) {
			presentation.reactivate(routingDecisionId);
		}
		else if (presentation.getPresentationStatus() != PresentationStatus.PRESENTED) {
			throw new ApiException(
					"ROUTING_STATE_CONFLICT",
					"The selected question has already been resolved and was not invalidated.",
					HttpStatus.CONFLICT);
		}
		assessment.selectQuestion(question);
	}

	private void updateCoverage(UUID assessmentId, List<CoverageResult> results, Instant now) {
		for (CoverageResult result : results) {
			AssessmentDomainCoverage coverage = coverageRepository
					.findByAssessmentIdAndDomainCode(assessmentId, result.domain())
					.orElseGet(() -> AssessmentDomainCoverage.create(assessmentId, result.domain()));
			coverage.update(
					result.status(),
					result.resolvedQuestionCount(),
					result.applicableQuestionCount(),
					now);
			coverageRepository.save(coverage);
		}
	}

	private AssessmentStatus targetStatus(DecisionType decisionType) {
		return switch (decisionType) {
			case NEXT_QUESTION, CLARIFICATION_REQUIRED -> AssessmentStatus.IN_PROGRESS;
			case ASSESSMENT_COMPLETED -> AssessmentStatus.READY_TO_SUBMIT;
			case INSUFFICIENT_INFORMATION -> AssessmentStatus.INSUFFICIENT_INFORMATION;
			case CLINICAL_ESCALATION_REQUIRED -> AssessmentStatus.CLINICAL_ESCALATION_REQUIRED;
		};
	}

	private RoutingOutcomeResponse outcome(
			Assessment assessment,
			RoutingResult result,
			QuestionContent content) {
		return new RoutingOutcomeResponse(
				assessment.getId(),
				result.decisionType(),
				content == null ? null : new QuestionResponse(
						content.reference().questionId(),
						content.reference().questionnaireCode(),
						content.reference().questionnaireVersion(),
						content.language(),
						content.text(),
						content.responseFormat(),
						content.options(),
						content.contentStatus(),
						content.voiceReadableText(),
						content.exampleText()),
				assessment.getStatus(),
				result.explanationCode(),
				assessment.getClinicalPolicyStatus(),
				assessment.getOptimisticLockVersion());
	}
}
