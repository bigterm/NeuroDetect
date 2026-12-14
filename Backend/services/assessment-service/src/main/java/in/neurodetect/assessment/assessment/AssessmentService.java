package in.neurodetect.assessment.assessment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import in.neurodetect.assessment.exception.ApiException;
import in.neurodetect.assessment.questionbank.InvalidQuestionContentException;
import in.neurodetect.assessment.questionbank.PublishedQuestionnaire;
import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.QuestionContent;
import in.neurodetect.assessment.questionbank.QuestionOption;
import in.neurodetect.assessment.routing.AdaptiveBeliefState;
import in.neurodetect.assessment.routing.PolicyQuestion;
import in.neurodetect.assessment.routing.PolicyStatus;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.routing.RoutingPolicy;
import in.neurodetect.assessment.routing.RoutingPolicyProvider;
import in.neurodetect.assessment.routing.RoutingPolicyUnavailableException;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManager;

@Service
public class AssessmentService {

	private static final String DEFAULT_LANGUAGE = "en";

	private final AssessmentRepository assessmentRepository;
	private final AssessmentResponseRepository responseRepository;
	private final QuestionPresentationRepository presentationRepository;
	private final RoutingDecisionRepository decisionRepository;
	private final AssessmentStateHistoryRepository stateHistoryRepository;
	private final AssessmentDomainCoverageRepository coverageRepository;
	private final AssessmentSnapshotRepository snapshotRepository;
	private final RoutingPolicyProvider policyProvider;
	private final QuestionBankGateway questionBankGateway;
	private final RoutingCoordinator routingCoordinator;
	private final ObjectMapper objectMapper;
	private final Environment environment;
	private final EntityManager entityManager;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private org.springframework.context.ApplicationEventPublisher eventPublisher;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private in.neurodetect.assessment.ai.AiModelPredictionClient aiModelPredictionClient;

	public AssessmentService(
			AssessmentRepository assessmentRepository,
			AssessmentResponseRepository responseRepository,
			QuestionPresentationRepository presentationRepository,
			RoutingDecisionRepository decisionRepository,
			AssessmentStateHistoryRepository stateHistoryRepository,
			AssessmentDomainCoverageRepository coverageRepository,
			AssessmentSnapshotRepository snapshotRepository,
			RoutingPolicyProvider policyProvider,
			QuestionBankGateway questionBankGateway,
			RoutingCoordinator routingCoordinator,
			ObjectMapper objectMapper,
			Environment environment,
			EntityManager entityManager) {
		this.assessmentRepository = assessmentRepository;
		this.responseRepository = responseRepository;
		this.presentationRepository = presentationRepository;
		this.decisionRepository = decisionRepository;
		this.stateHistoryRepository = stateHistoryRepository;
		this.coverageRepository = coverageRepository;
		this.snapshotRepository = snapshotRepository;
		this.policyProvider = policyProvider;
		this.questionBankGateway = questionBankGateway;
		this.routingCoordinator = routingCoordinator;
		this.objectMapper = objectMapper;
		this.environment = environment;
		this.entityManager = entityManager;
	}

	@Transactional
	public StartAssessmentResponse startAssessment(StartAssessmentRequest request) {
		RoutingPolicy policy = policyProvider.currentPolicy(request.questionnaireCode());
		validateRequestedQuestionnaireVersion(policy, request.questionnaireVersion());
		verifyPolicyMayRun(policy);
		Map<String, Integer> questionnaireVersions = validateAndPinQuestionnaires(policy);

		Assessment assessment = Assessment.create(
				request.participantReference(),
				policy.policyId(),
				policy.version(),
				policy.status(),
				questionnaireVersions);
		assessment = assessmentRepository.saveAndFlush(assessment);
		Instant createdAt = assessment.getCreatedAt();
		routingCoordinator.recordState(
				assessment.getId(), null, "CREATED", "ASSESSMENT_CREATED", createdAt);
		routingCoordinator.recordState(
				assessment.getId(), "CREATED", AssessmentStatus.INTAKE_IN_PROGRESS.name(),
				"INTAKE_STARTED", createdAt);
		stateHistoryRepository.flush();
		entityManager.refresh(assessment);

		return new StartAssessmentResponse(
				assessment.getId(),
				assessment.getStatus(),
				assessment.getPinnedPolicyId(),
				assessment.getPinnedPolicyVersion(),
				assessment.getClinicalPolicyStatus(),
				pinnedQuestionnaires(assessment),
				assessment.getOptimisticLockVersion());
	}

	private void validateRequestedQuestionnaireVersion(RoutingPolicy policy, Integer requestedVersion) {
		if (requestedVersion == null) {
			return;
		}
		boolean matchesPinnedVersion = !policy.questions().isEmpty() && policy.questions().stream()
				.allMatch(question -> question.reference().questionnaireVersion() == requestedVersion);
		if (!matchesPinnedVersion) {
			throw new ApiException(
					"QUESTIONNAIRE_VERSION_CHANGED",
					"The published questionnaire changed. Reload the screening instruments and try again.",
					HttpStatus.CONFLICT);
		}
	}

	@Transactional(readOnly = true)
	public AssessmentResponseView getAssessment(UUID assessmentId) {
		return toView(requireAssessment(assessmentId));
	}

	@Transactional
	public RoutingOutcomeResponse saveIntake(UUID assessmentId, IntakeRequest request) {
		return saveIntake(assessmentId, request, DEFAULT_LANGUAGE);
	}

	@Transactional
	public RoutingOutcomeResponse saveIntake(UUID assessmentId, IntakeRequest request, String language) {
		Assessment assessment = lockAssessment(assessmentId);
		assertVersion(assessment, request.expectedAssessmentVersion());
		requireStatus(assessment, AssessmentStatus.INTAKE_IN_PROGRESS);
		if (request.firstConcernAgeMonths() > request.ageMonths()) {
			throw badRequest(
					"INVALID_INTAKE",
					"The age when concerns were first noticed cannot exceed the child's current age.");
		}
		assessment.saveIntake(
				request.ageMonths(),
				request.district().trim(),
				request.firstConcernAgeMonths(),
				Set.copyOf(request.presentingConcerns()));
		routingCoordinator.transitionTo(
				assessment,
				AssessmentStatus.IN_PROGRESS,
				"INTAKE_COMPLETED",
				Instant.now());
		RoutingOutcomeResponse routed = routingCoordinator.route(assessment, null);
		if (language == null || language.isBlank() || DEFAULT_LANGUAGE.equalsIgnoreCase(language)
				|| routed.question() == null) {
			return routed;
		}
		return routingCoordinator.currentOutcome(assessment, language);
	}

	@Transactional(readOnly = true)
	public RoutingOutcomeResponse getCurrentQuestion(UUID assessmentId) {
		return getCurrentQuestion(assessmentId, DEFAULT_LANGUAGE);
	}

	@Transactional(readOnly = true)
	public RoutingOutcomeResponse getCurrentQuestion(UUID assessmentId, String language) {
		Assessment assessment = requireAssessment(assessmentId);
		if (assessment.getStatus() == AssessmentStatus.INTAKE_IN_PROGRESS) {
			throw invalidState("Intake information must be completed before a question is available.");
		}
		return routingCoordinator.currentOutcome(assessment, language);
	}

	@Transactional(readOnly = true)
	public AdaptiveBeliefState getAdaptiveState(UUID assessmentId) {
		Assessment assessment = requireAssessment(assessmentId);
		AdaptiveBeliefState belief = routingCoordinator.adaptiveState(assessment);
		AssessmentSnapshot snapshot = snapshotRepository.findByAssessmentId(assessmentId).orElse(null);
		if (snapshot != null && snapshot.getSnapshotPayload() != null) {
			try {
				tools.jackson.databind.JsonNode root = objectMapper.readTree(snapshot.getSnapshotPayload());
				tools.jackson.databind.JsonNode ai = root.path("aiPrediction");
				if (!ai.isMissingNode() && !ai.isNull()) {
					return new AdaptiveBeliefState(
							belief.asdProbability(),
							belief.adhdProbability(),
							belief.asdAdhdProbability(),
							belief.healthyProbability(),
							belief.leadingCategory(),
							ai.has("confidence") ? ai.path("confidence").asDouble(belief.confidence()) : belief.confidence(),
							belief.topTwoMargin(),
							belief.entropy(),
							belief.answeredCount(),
							belief.uncertainCount(),
							belief.uncertainRatio(),
							belief.redFlagCount(),
							belief.redFlagQuestionIds(),
							belief.activePathway(),
							belief.categorySwitched(),
							belief.sufficientToStop(),
							belief.stoppingReason(),
							belief.topTriggerQuestionIds(),
							ai.has("asdRating") ? ai.path("asdRating").asDouble(belief.asdRating()) : belief.asdRating(),
							ai.has("adhdRating") ? ai.path("adhdRating").asDouble(belief.adhdRating()) : belief.adhdRating(),
							ai.has("asdAdhdRating") ? ai.path("asdAdhdRating").asDouble(belief.asdAdhdRating()) : belief.asdAdhdRating(),
							ai.has("normalRating") ? ai.path("normalRating").asDouble(belief.normalRating()) : belief.normalRating(),
							ai.path("predictedCategory").asString(belief.aiPredictedCategory()),
							ai.path("servedByModelTag").asString(null),
							ai.path("rationale").asString(null));
				}
			} catch (Exception ignored) {
				// Fall back to computed adaptive belief state
			}
		}
		return belief;
	}

	@Transactional
	public AnswerSubmissionResponse submitAnswer(UUID assessmentId, AnswerSubmissionRequest request) {
		return submitAnswer(assessmentId, request, DEFAULT_LANGUAGE);
	}

	@Transactional
	public AnswerSubmissionResponse submitAnswer(UUID assessmentId, AnswerSubmissionRequest request, String language) {
		String safeLanguage = (language == null || language.isBlank()) ? DEFAULT_LANGUAGE : language;
		Assessment assessment = lockAssessment(assessmentId);
		String idempotencyKey = request.idempotencyKey().trim();
		AssessmentResponse previousAttempt = responseRepository
				.findByAssessmentIdAndIdempotencyKey(assessmentId, idempotencyKey)
				.orElse(null);
		if (previousAttempt != null) {
			assertSameAnswerAttempt(previousAttempt, request);
			return answerResult(previousAttempt, routingCoordinator.currentOutcome(assessment, safeLanguage));
		}

		assertVersion(assessment, request.expectedAssessmentVersion());
		requireStatus(assessment, AssessmentStatus.IN_PROGRESS);
		QuestionReference reference = new QuestionReference(
				request.questionId(), request.questionnaireCode(), request.questionnaireVersion());
		assertCurrentQuestion(assessment, reference);
		PolicyQuestion policyQuestion = policyQuestion(assessment, reference);
		if (request.answerStatus() == AnswerStatus.SKIPPED) {
			throw badRequest("INVALID_ANSWER_STATUS", "Use the skip operation to skip the current question.");
		}
		String normalizedAnswer = validateAnswer(
				policyQuestion,
				request.answerStatus(),
				request.normalizedAnswer());
		String originalText = validateOriginalText(request.originalResponseText());
		validateQuestionContent(reference, policyQuestion);

		QuestionPresentation presentation = currentPresentation(assessmentId, reference);
		AssessmentResponse response = AssessmentResponse.firstRevision(
				assessmentId,
				reference,
				request.answerStatus(),
				normalizedAnswer,
				originalText,
				request.answerSource(),
				idempotencyKey,
				Instant.now());
		responseRepository.saveAndFlush(response);
		if (request.answerStatus() != AnswerStatus.UNRESOLVED) {
			presentation.markAnswered();
			presentationRepository.save(presentation);
		}
		RoutingOutcomeResponse outcome = routingCoordinator.route(assessment, response.getId());
		if (!DEFAULT_LANGUAGE.equalsIgnoreCase(safeLanguage) && outcome.question() != null) {
			outcome = routingCoordinator.currentOutcome(assessment, safeLanguage);
		}
		return answerResult(response, outcome);
	}

	@Transactional
	public AnswerSubmissionResponse skipQuestion(UUID assessmentId, SkipQuestionRequest request) {
		Assessment assessment = lockAssessment(assessmentId);
		String idempotencyKey = request.idempotencyKey().trim();
		AssessmentResponse previousAttempt = responseRepository
				.findByAssessmentIdAndIdempotencyKey(assessmentId, idempotencyKey)
				.orElse(null);
		if (previousAttempt != null) {
			assertSameSkipAttempt(previousAttempt, request);
			return answerResult(previousAttempt, routingCoordinator.currentOutcome(assessment));
		}

		assertVersion(assessment, request.expectedAssessmentVersion());
		requireStatus(assessment, AssessmentStatus.IN_PROGRESS);
		QuestionReference reference = new QuestionReference(
				request.questionId(), request.questionnaireCode(), request.questionnaireVersion());
		assertCurrentQuestion(assessment, reference);
		PolicyQuestion policyQuestion = policyQuestion(assessment, reference);
		if (!policyQuestion.skippable()) {
			throw new ApiException(
					"QUESTION_NOT_SKIPPABLE",
					"The active routing policy does not permit this question to be skipped.",
					HttpStatus.CONFLICT);
		}
		validateQuestionContent(reference, policyQuestion);
		QuestionPresentation presentation = currentPresentation(assessmentId, reference);
		AssessmentResponse response = AssessmentResponse.firstRevision(
				assessmentId,
				reference,
				AnswerStatus.SKIPPED,
				null,
				null,
				AnswerSource.CAREGIVER_SELECTED,
				idempotencyKey,
				Instant.now());
		responseRepository.saveAndFlush(response);
		presentation.markSkipped();
		presentationRepository.save(presentation);
		RoutingOutcomeResponse outcome = routingCoordinator.route(assessment, response.getId());
		return answerResult(response, outcome);
	}

	@Transactional
	public AnswerSubmissionResponse correctAnswer(
			UUID assessmentId,
			UUID answerId,
			AnswerCorrectionRequest request) {
		Assessment assessment = lockAssessment(assessmentId);
		String idempotencyKey = request.idempotencyKey().trim();
		AssessmentResponse previousAttempt = responseRepository
				.findByAssessmentIdAndIdempotencyKey(assessmentId, idempotencyKey)
				.orElse(null);
		if (previousAttempt != null) {
			assertSameCorrectionAttempt(previousAttempt, answerId, request);
			return answerResult(previousAttempt, routingCoordinator.currentOutcome(assessment));
		}

		assertVersion(assessment, request.expectedAssessmentVersion());
		requireCorrectionState(assessment);
		AssessmentResponse current = responseRepository
				.findByAssessmentIdAndAnswerIdAndRecordStatus(
						assessmentId, answerId, ResponseRecordStatus.ACTIVE)
				.orElseThrow(() -> new ApiException(
						"ANSWER_NOT_FOUND",
						"The active answer revision was not found.",
						HttpStatus.NOT_FOUND));
		PolicyQuestion policyQuestion = policyQuestion(assessment, current.getQuestionReference());
		if (request.answerStatus() == AnswerStatus.SKIPPED && !policyQuestion.skippable()) {
			throw new ApiException(
					"QUESTION_NOT_SKIPPABLE",
					"The active routing policy does not permit this question to be skipped.",
					HttpStatus.CONFLICT);
		}
		String normalizedAnswer = validateAnswer(
				policyQuestion,
				request.answerStatus(),
				request.normalizedAnswer());
		String originalText = validateOriginalText(request.originalResponseText());
		validateQuestionContent(current.getQuestionReference(), policyQuestion);

		Instant correctionTime = Instant.now();
		AssessmentResponse corrected = current.correctedRevision(
				request.answerStatus(),
				normalizedAnswer,
				originalText,
				request.answerSource(),
				idempotencyKey,
				correctionTime);
		responseRepository.saveAndFlush(current);

		List<AssessmentResponse> downstream = responseRepository
				.findByAssessmentIdAndRecordStatusAndAnsweredAtAfterOrderByAnsweredAtAsc(
						assessmentId,
						ResponseRecordStatus.ACTIVE,
						current.getAnsweredAt());
		for (AssessmentResponse downstreamResponse : downstream) {
			downstreamResponse.invalidate(correctionTime);
			presentationRepository
					.findByAssessmentIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersion(
							assessmentId,
							downstreamResponse.getQuestionId(),
							downstreamResponse.getQuestionnaireCode(),
							downstreamResponse.getQuestionnaireVersion())
					.ifPresent(QuestionPresentation::invalidate);
		}
		if (!downstream.isEmpty()) {
			responseRepository.saveAllAndFlush(downstream);
		}

		QuestionPresentation correctedPresentation = presentationRepository
				.findByAssessmentIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersion(
						assessmentId,
						current.getQuestionId(),
						current.getQuestionnaireCode(),
						current.getQuestionnaireVersion())
				.orElseThrow(() -> new IllegalStateException("The corrected answer has no presentation record"));
		if (request.answerStatus() == AnswerStatus.UNRESOLVED) {
			correctedPresentation.invalidate();
		}
		else if (request.answerStatus() == AnswerStatus.SKIPPED) {
			correctedPresentation.markSkipped();
		}
		else {
			correctedPresentation.markAnswered();
		}
		responseRepository.saveAndFlush(corrected);
		RoutingOutcomeResponse outcome = routingCoordinator.route(assessment, corrected.getId());
		return answerResult(corrected, outcome);
	}

	@Transactional
	public AssessmentResponseView pause(UUID assessmentId, VersionedActionRequest request) {
		Assessment assessment = lockAssessment(assessmentId);
		assertVersion(assessment, request.expectedAssessmentVersion());
		requireStatus(assessment, AssessmentStatus.IN_PROGRESS);
		routingCoordinator.transitionTo(
				assessment, AssessmentStatus.PAUSED, "ASSESSMENT_PAUSED", Instant.now());
		assessmentRepository.saveAndFlush(assessment);
		entityManager.refresh(assessment);
		return toView(assessment);
	}

	@Transactional
	public RoutingOutcomeResponse resume(UUID assessmentId, VersionedActionRequest request) {
		Assessment assessment = lockAssessment(assessmentId);
		assertVersion(assessment, request.expectedAssessmentVersion());
		requireStatus(assessment, AssessmentStatus.PAUSED);
		routingCoordinator.transitionTo(
				assessment, AssessmentStatus.IN_PROGRESS, "ASSESSMENT_RESUMED", Instant.now());
		assessmentRepository.saveAndFlush(assessment);
		entityManager.refresh(assessment);
		return routingCoordinator.currentOutcome(assessment);
	}

	@Transactional(readOnly = true)
	public ProgressResponse getProgress(UUID assessmentId) {
		Assessment assessment = requireAssessment(assessmentId);
		List<DomainCoverageResponse> coverage = coverageRepository
				.findByAssessmentIdOrderByDomainCode(assessmentId)
				.stream()
				.map(item -> new DomainCoverageResponse(
						item.getDomainCode(),
						item.getCoverageStatus(),
						item.getResolvedQuestionCount(),
						item.getApplicableQuestionCount()))
				.toList();
		return new ProgressResponse(
				assessmentId,
				assessment.getStatus(),
				presentationRepository.findByAssessmentIdOrderByPresentationSequence(assessmentId).size(),
				responseRepository.countByAssessmentIdAndRecordStatus(
						assessmentId, ResponseRecordStatus.ACTIVE),
				coverage,
				questionReferenceResponse(assessment.getCurrentQuestionReference()),
				assessment.getOptimisticLockVersion());
	}

	@Transactional
	public SubmissionResponse submitAssessment(UUID assessmentId, SubmitAssessmentRequest request) {
		Assessment assessment = lockAssessment(assessmentId);
		if (assessment.getStatus() == AssessmentStatus.SUBMITTED) {
			AssessmentSnapshot snapshot = snapshotRepository.findByAssessmentId(assessmentId)
					.orElseThrow(() -> new IllegalStateException("Submitted assessment has no snapshot"));
			return submissionResponse(assessment, snapshot);
		}
		assertVersion(assessment, request.expectedAssessmentVersion());
		if (assessment.getStatus() != AssessmentStatus.READY_TO_SUBMIT
				&& assessment.getStatus() != AssessmentStatus.INSUFFICIENT_INFORMATION
				&& assessment.getStatus() != AssessmentStatus.CLINICAL_ESCALATION_REQUIRED) {
			throw invalidState("The assessment has not reached a state that can be submitted.");
		}

		Instant submittedAt = Instant.now();
		AssessmentStatus previousStatus = assessment.getStatus();
		assessment.markSubmitted(submittedAt);
		routingCoordinator.recordState(
				assessmentId,
				previousStatus.name(),
				AssessmentStatus.SUBMITTED.name(),
				"ASSESSMENT_SUBMITTED",
				submittedAt);
		assessmentRepository.saveAndFlush(assessment);
		entityManager.refresh(assessment);

		String payload = createSnapshotPayload(assessment);
		AssessmentSnapshot snapshot = AssessmentSnapshot.create(
				assessmentId,
				payload,
				sha256(payload),
				submittedAt);
		snapshotRepository.saveAndFlush(snapshot);

		if (eventPublisher != null) {
			AdaptiveBeliefState finalState = getAdaptiveState(assessment.getId());
			eventPublisher.publishEvent(new in.neurodetect.assessment.cases.AssessmentSubmittedEvent(
					assessment.getId(),
					snapshot.getSnapshotSha256().substring(0, 16).toUpperCase(),
					assessment.getParticipantReference(),
					submittedAt,
					finalState.aiPredictedCategory(),
					finalState.confidence(),
					finalState.asdRating(),
					finalState.adhdRating(),
					finalState.asdAdhdRating(),
					finalState.normalRating()));
		}

		return submissionResponse(assessment, snapshot);
	}

	@Transactional(readOnly = true)
	public AssessmentSnapshotView getSnapshot(UUID assessmentId) {
		AssessmentSnapshot snapshot = snapshotRepository.findByAssessmentId(assessmentId)
				.orElseThrow(() -> new ApiException(
						"SNAPSHOT_NOT_FOUND",
						"No immutable snapshot exists for this assessment.",
						HttpStatus.NOT_FOUND));
		return new AssessmentSnapshotView(
				snapshot.getId(),
				snapshot.getAssessmentId(),
				snapshot.getSnapshotPayload(),
				snapshot.getSnapshotSha256(),
				snapshot.getCreatedAt());
	}

	@Transactional(readOnly = true)
	public List<RoutingDecisionResponse> getRoutingHistory(UUID assessmentId) {
		requireAssessment(assessmentId);
		return decisionRepository.findByAssessmentIdOrderByDecisionSequence(assessmentId).stream()
				.map(decision -> new RoutingDecisionResponse(
						decision.getId(),
						decision.getDecisionSequence(),
						decision.getDecisionType(),
						questionReferenceResponse(decision.getSelectedQuestionReference()),
						decision.getTriggeringAnswerReference(),
						decision.getExplanationCode(),
						decision.getPolicyId(),
						decision.getPolicyVersion(),
						decision.getCreatedAt()))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<QuestionAuditResponse> getQuestionAudit(UUID assessmentId) {
		Assessment assessment = requireAssessment(assessmentId);
		RoutingPolicy policy = routingCoordinator.pinnedPolicy(assessment);
		Map<String, AssessmentResponse> activeResponses = responseRepository
				.findByAssessmentIdAndRecordStatusOrderByAnsweredAtAscRevisionNumberAsc(
						assessmentId, ResponseRecordStatus.ACTIVE)
				.stream()
				.collect(java.util.stream.Collectors.toMap(
						AssessmentResponse::getQuestionId,
						response -> response));
		Map<String, QuestionPresentation> presentations = presentationRepository
				.findByAssessmentIdOrderByPresentationSequence(assessmentId)
				.stream()
				.collect(java.util.stream.Collectors.toMap(
						presentation -> presentation.getQuestionReference().questionId(),
						presentation -> presentation));
		var context = routingCoordinator.routingContext(assessment);
		return policy.questions().stream()
				.map(question -> {
					AssessmentResponse response = activeResponses.get(question.reference().questionId());
					QuestionPresentation presentation = presentations.get(question.reference().questionId());
					String eligibilityReason = question.eligibilityCode(context);
					return new QuestionAuditResponse(
							question.reference().questionId(),
							question.reference().questionnaireCode(),
							question.reference().questionnaireVersion(),
							question.domain(),
							response == null
									? QuestionAdministrationStatus.NOT_ASKED
									: QuestionAdministrationStatus.valueOf(response.getAnswerStatus().name()),
							presentation == null ? null : presentation.getPresentationStatus(),
							"ELIGIBLE".equals(eligibilityReason),
							eligibilityReason);
				})
				.toList();
	}

	private Map<String, Integer> validateAndPinQuestionnaires(RoutingPolicy policy) {
		Map<String, Integer> policyVersions = new TreeMap<>();
		for (PolicyQuestion question : policy.questions()) {
			QuestionReference reference = question.reference();
			Integer existing = policyVersions.putIfAbsent(
					reference.questionnaireCode(), reference.questionnaireVersion());
			if (existing != null && existing != reference.questionnaireVersion()) {
				throw new RoutingPolicyUnavailableException(
						"The routing policy references multiple versions of the same questionnaire");
			}
		}

		Map<String, Integer> publishedVersions = new TreeMap<>();
		for (PublishedQuestionnaire published : questionBankGateway.listPublishedQuestionnaires()) {
			Integer duplicate = publishedVersions.putIfAbsent(published.code(), published.publishedVersion());
			if (duplicate != null && duplicate != published.publishedVersion()) {
				throw new InvalidQuestionContentException(
						"INVALID_QUESTION_BANK_RESPONSE",
						"Question Bank returned conflicting questionnaire versions");
			}
		}
		for (Map.Entry<String, Integer> pinned : policyVersions.entrySet()) {
			if (!Objects.equals(publishedVersions.get(pinned.getKey()), pinned.getValue())) {
				throw new InvalidQuestionContentException(
						"INCORRECT_QUESTION_VERSION",
						"The routing policy questionnaire version is not published by Question Bank");
			}
		}
		for (PolicyQuestion question : policy.questions()) {
			validateQuestionContent(question.reference(), question);
		}
		return Map.copyOf(policyVersions);
	}

	void verifyPolicyMayRun(RoutingPolicy policy) {
		boolean developmentProfile = Arrays.stream(environment.getActiveProfiles())
				.anyMatch(profile -> "local".equals(profile)
						|| "test".equals(profile)
						|| "integration".equals(profile));
		if (policy.status() == PolicyStatus.SYNTHETIC_TEST_ONLY && !developmentProfile) {
			throw new RoutingPolicyUnavailableException(
					"Synthetic routing policies are disabled outside local/test/integration profiles");
		}
	}

	private PolicyQuestion policyQuestion(Assessment assessment, QuestionReference reference) {
		PolicyQuestion question;
		try {
			question = routingCoordinator.pinnedPolicy(assessment).question(reference.questionId());
		}
		catch (IllegalArgumentException exception) {
			throw new ApiException(
					"UNKNOWN_QUESTION",
					"The question is not part of the assessment's pinned policy.",
					HttpStatus.NOT_FOUND);
		}
		if (!question.reference().equals(reference)) {
			throw new ApiException(
					"INCORRECT_QUESTION_VERSION",
					"The question reference does not match the pinned policy.",
					HttpStatus.CONFLICT);
		}
		return question;
	}

	private void validateQuestionContent(QuestionReference reference, PolicyQuestion policyQuestion) {
		QuestionContent content = questionBankGateway.getQuestion(reference, DEFAULT_LANGUAGE);
		if (!policyQuestion.responseSchema().responseFormat().equals(content.responseFormat())) {
			throw new InvalidQuestionContentException(
					"INVALID_RESPONSE_SCHEMA",
					"Question Bank response metadata does not match the pinned policy");
		}
		Set<String> optionCodes = content.options().stream()
				.map(QuestionOption::code)
				.collect(java.util.stream.Collectors.toUnmodifiableSet());
		if (!policyQuestion.responseSchema().allowedValues().equals(optionCodes)) {
			throw new InvalidQuestionContentException(
					"INVALID_RESPONSE_SCHEMA",
					"Question Bank response options do not match the pinned policy");
		}
	}

	private String validateAnswer(
			PolicyQuestion policyQuestion,
			AnswerStatus answerStatus,
			String normalizedAnswer) {
		try {
			return policyQuestion.responseSchema().validateAndNormalize(answerStatus, normalizedAnswer);
		}
		catch (IllegalArgumentException exception) {
			throw badRequest("INVALID_ANSWER", exception.getMessage());
		}
	}

	private String validateOriginalText(String originalText) {
		if (originalText != null && originalText.isBlank()) {
			throw badRequest("INVALID_ANSWER", "Original response text must not be blank when supplied.");
		}
		return originalText;
	}

	private QuestionPresentation currentPresentation(UUID assessmentId, QuestionReference reference) {
		QuestionPresentation presentation = presentationRepository
				.findByAssessmentIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersion(
						assessmentId,
						reference.questionId(),
						reference.questionnaireCode(),
						reference.questionnaireVersion())
				.orElseThrow(() -> new IllegalStateException("The current question has no presentation record"));
		if (presentation.getPresentationStatus() != PresentationStatus.PRESENTED) {
			throw new ApiException(
					"QUESTION_ALREADY_RESOLVED",
					"The current question has already been resolved.",
					HttpStatus.CONFLICT);
		}
		return presentation;
	}

	private void assertCurrentQuestion(Assessment assessment, QuestionReference requested) {
		QuestionReference current = assessment.getCurrentQuestionReference();
		if (!requested.equals(current)) {
			throw new ApiException(
					"QUESTION_NOT_CURRENT",
					"The submitted question is not the assessment's current eligible question.",
					HttpStatus.CONFLICT);
		}
	}

	private void assertSameAnswerAttempt(AssessmentResponse existing, AnswerSubmissionRequest request) {
		boolean same = existing.getQuestionReference().equals(new QuestionReference(
				request.questionId(), request.questionnaireCode(), request.questionnaireVersion()))
				&& existing.getAnswerStatus() == request.answerStatus()
				&& Objects.equals(existing.getNormalizedAnswer(), normalizedForComparison(request.normalizedAnswer()))
				&& Objects.equals(existing.getOriginalResponseText(), request.originalResponseText())
				&& existing.getAnswerSource() == request.answerSource();
		if (!same) {
			throw idempotencyConflict();
		}
	}

	private void assertSameSkipAttempt(AssessmentResponse existing, SkipQuestionRequest request) {
		boolean same = existing.getQuestionReference().equals(new QuestionReference(
				request.questionId(), request.questionnaireCode(), request.questionnaireVersion()))
				&& existing.getAnswerStatus() == AnswerStatus.SKIPPED;
		if (!same) {
			throw idempotencyConflict();
		}
	}

	private void assertSameCorrectionAttempt(
			AssessmentResponse existing,
			UUID answerId,
			AnswerCorrectionRequest request) {
		boolean same = existing.getAnswerId().equals(answerId)
				&& existing.getAnswerStatus() == request.answerStatus()
				&& Objects.equals(existing.getNormalizedAnswer(), normalizedForComparison(request.normalizedAnswer()))
				&& Objects.equals(existing.getOriginalResponseText(), request.originalResponseText())
				&& existing.getAnswerSource() == request.answerSource();
		if (!same) {
			throw idempotencyConflict();
		}
	}

	private String normalizedForComparison(String value) {
		return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
	}

	private ApiException idempotencyConflict() {
		return new ApiException(
				"IDEMPOTENCY_KEY_CONFLICT",
				"The idempotency key was already used for a different operation.",
				HttpStatus.CONFLICT);
	}

	private void assertVersion(Assessment assessment, long expectedVersion) {
		if (assessment.getOptimisticLockVersion() != expectedVersion) {
			throw new ApiException(
					"ASSESSMENT_VERSION_CONFLICT",
					"The assessment was changed by another request.",
					HttpStatus.CONFLICT);
		}
	}

	private void requireStatus(Assessment assessment, AssessmentStatus requiredStatus) {
		if (assessment.getStatus() != requiredStatus) {
			throw invalidState("This operation requires assessment status " + requiredStatus + ".");
		}
	}

	private void requireCorrectionState(Assessment assessment) {
		if (assessment.getStatus() != AssessmentStatus.IN_PROGRESS
				&& assessment.getStatus() != AssessmentStatus.READY_TO_SUBMIT
				&& assessment.getStatus() != AssessmentStatus.INSUFFICIENT_INFORMATION
				&& assessment.getStatus() != AssessmentStatus.CLINICAL_ESCALATION_REQUIRED) {
			throw invalidState("Answers cannot be corrected in the current assessment state.");
		}
	}

	private ApiException invalidState(String message) {
		return new ApiException("INVALID_ASSESSMENT_STATE", message, HttpStatus.CONFLICT);
	}

	private ApiException badRequest(String code, String message) {
		return new ApiException(code, message, HttpStatus.BAD_REQUEST);
	}

	private Assessment lockAssessment(UUID assessmentId) {
		return assessmentRepository.findByIdForUpdate(assessmentId)
				.orElseThrow(() -> assessmentNotFound(assessmentId));
	}

	private Assessment requireAssessment(UUID assessmentId) {
		return assessmentRepository.findById(assessmentId)
				.orElseThrow(() -> assessmentNotFound(assessmentId));
	}

	private ApiException assessmentNotFound(UUID assessmentId) {
		return new ApiException(
				"ASSESSMENT_NOT_FOUND",
				"Assessment " + assessmentId + " was not found.",
				HttpStatus.NOT_FOUND);
	}

	private AnswerSubmissionResponse answerResult(
			AssessmentResponse response,
			RoutingOutcomeResponse outcome) {
		return new AnswerSubmissionResponse(
				response.getAnswerId(), response.getRevisionNumber(), outcome);
	}

	private AssessmentResponseView toView(Assessment assessment) {
		return new AssessmentResponseView(
				assessment.getId(),
				assessment.getParticipantReference(),
				assessment.getRespondentType(),
				assessment.getStatus(),
				assessment.getAgeMonths(),
				assessment.getDistrict(),
				assessment.getFirstConcernAgeMonths(),
				assessment.getPresentingConcerns(),
				assessment.getPinnedPolicyId(),
				assessment.getPinnedPolicyVersion(),
				assessment.getClinicalPolicyStatus(),
				pinnedQuestionnaires(assessment),
				questionReferenceResponse(assessment.getCurrentQuestionReference()),
				assessment.getOptimisticLockVersion(),
				assessment.getCreatedAt(),
				assessment.getUpdatedAt(),
				assessment.getSubmittedAt());
	}

	private List<PinnedQuestionnaireResponse> pinnedQuestionnaires(Assessment assessment) {
		return assessment.getQuestionnaireVersions().entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.map(entry -> new PinnedQuestionnaireResponse(entry.getKey(), entry.getValue()))
				.toList();
	}

	private AssessmentResponseView.QuestionReferenceResponse questionReferenceResponse(
			QuestionReference reference) {
		return reference == null ? null : new AssessmentResponseView.QuestionReferenceResponse(
				reference.questionId(),
				reference.questionnaireCode(),
				reference.questionnaireVersion());
	}

	private SubmissionResponse submissionResponse(Assessment assessment, AssessmentSnapshot snapshot) {
		return new SubmissionResponse(
				assessment.getId(),
				snapshot.getId(),
				snapshot.getSnapshotSha256(),
				assessment.getStatus(),
				assessment.getSubmittedAt(),
				assessment.getOptimisticLockVersion());
	}

	private String createSnapshotPayload(Assessment assessment) {
		Map<String, Object> document = new LinkedHashMap<>();
		document.put("schemaVersion", 1);
		document.put("assessment", snapshotAssessment(assessment));
		document.put("responses", responseRepository
				.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(assessment.getId())
				.stream().map(this::snapshotResponse).toList());
		document.put("questionPresentations", presentationRepository
				.findByAssessmentIdOrderByPresentationSequence(assessment.getId())
				.stream().map(this::snapshotPresentation).toList());
		document.put("routingDecisions", decisionRepository
				.findByAssessmentIdOrderByDecisionSequence(assessment.getId())
				.stream().map(this::snapshotDecision).toList());
		document.put("stateHistory", stateHistoryRepository
				.findByAssessmentIdOrderByTransitionSequence(assessment.getId())
				.stream().map(this::snapshotState).toList());
		document.put("domainCoverage", coverageRepository
				.findByAssessmentIdOrderByDomainCode(assessment.getId())
				.stream().map(this::snapshotCoverage).toList());

		// Compute and persist AI model prediction + 0-10 category ratings inside the immutable snapshot
		AdaptiveBeliefState belief = routingCoordinator.adaptiveState(assessment);
		List<AssessmentResponse> activeResponses = responseRepository
				.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(assessment.getId())
				.stream()
				.filter(r -> r.getRecordStatus() == ResponseRecordStatus.ACTIVE)
				.toList();
		String answersSummary = activeResponses.stream()
				.map(r -> r.getQuestionId() + "=" + (r.getNormalizedAnswer() != null ? r.getNormalizedAnswer() : r.getAnswerStatus().name()))
				.collect(java.util.stream.Collectors.joining("; "));
		in.neurodetect.assessment.ai.AiModelPredictionClient.AiPredictionResult aiPred = aiModelPredictionClient != null
				? aiModelPredictionClient.predict(assessment.getId(), assessment.getAgeMonths(), "en", answersSummary, belief)
				: new in.neurodetect.assessment.ai.AiModelPredictionClient.AiPredictionResult(
						"bayesian-cat-v2",
						"HEALTHY".equalsIgnoreCase(belief.leadingCategory()) ? "NORMAL" : belief.leadingCategory(),
						belief.confidence(),
						belief.asdRating(),
						belief.adhdRating(),
						belief.asdAdhdRating(),
						belief.normalRating(),
						"Derived from calibrated Bayesian adaptive screening responses.",
						false);
		Map<String, Object> aiMap = new LinkedHashMap<>();
		aiMap.put("servedByModelTag", aiPred.servedByModelTag());
		aiMap.put("predictedCategory", aiPred.predictedCategory());
		aiMap.put("confidence", aiPred.confidence());
		aiMap.put("asdRating", aiPred.asdRating());
		aiMap.put("adhdRating", aiPred.adhdRating());
		aiMap.put("asdAdhdRating", aiPred.asdAdhdRating());
		aiMap.put("normalRating", aiPred.normalRating());
		aiMap.put("rationale", aiPred.rationale());
		aiMap.put("usedOllama", aiPred.usedOllama());
		aiMap.put("topTriggerQuestionIds", belief.topTriggerQuestionIds());
		aiMap.put("redFlagQuestionIds", belief.redFlagQuestionIds());
		document.put("aiPrediction", aiMap);
		try {
			return objectMapper.writeValueAsString(document);
		}
		catch (JacksonException exception) {
			throw new IllegalStateException("Could not create the immutable assessment snapshot", exception);
		}
	}

	private Map<String, Object> snapshotAssessment(Assessment assessment) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("assessmentId", assessment.getId());
		item.put("participantReference", assessment.getParticipantReference());
		item.put("respondentType", assessment.getRespondentType());
		item.put("status", assessment.getStatus());
		item.put("ageMonths", assessment.getAgeMonths());
		item.put("district", assessment.getDistrict());
		item.put("firstConcernAgeMonths", assessment.getFirstConcernAgeMonths());
		item.put("presentingConcerns", assessment.getPresentingConcerns().stream().sorted().toList());
		item.put("policyId", assessment.getPinnedPolicyId());
		item.put("policyVersion", assessment.getPinnedPolicyVersion());
		item.put("clinicalPolicyStatus", assessment.getClinicalPolicyStatus());
		item.put("questionnaireVersions", new TreeMap<>(assessment.getQuestionnaireVersions()));
		item.put("createdAt", assessment.getCreatedAt());
		item.put("submittedAt", assessment.getSubmittedAt());
		item.put("assessmentVersion", assessment.getOptimisticLockVersion());
		return item;
	}

	private Map<String, Object> snapshotResponse(AssessmentResponse response) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("responseRevisionId", response.getId());
		item.put("answerId", response.getAnswerId());
		item.put("question", snapshotQuestion(response.getQuestionReference()));
		item.put("answerStatus", response.getAnswerStatus());
		item.put("normalizedAnswer", response.getNormalizedAnswer());
		item.put("originalResponseText", response.getOriginalResponseText());
		item.put("answerSource", response.getAnswerSource());
		item.put("recordStatus", response.getRecordStatus());
		item.put("answeredAt", response.getAnsweredAt());
		item.put("correctedAt", response.getCorrectedAt());
		item.put("revisionNumber", response.getRevisionNumber());
		return item;
	}

	private Map<String, Object> snapshotPresentation(QuestionPresentation presentation) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("presentationId", presentation.getId());
		item.put("question", snapshotQuestion(presentation.getQuestionReference()));
		item.put("sequence", presentation.getPresentationSequence());
		item.put("routingDecisionId", presentation.getRoutingDecisionId());
		item.put("presentedAt", presentation.getPresentedAt());
		item.put("status", presentation.getPresentationStatus());
		return item;
	}

	private Map<String, Object> snapshotDecision(RoutingDecision decision) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("decisionId", decision.getId());
		item.put("sequence", decision.getDecisionSequence());
		item.put("policyId", decision.getPolicyId());
		item.put("policyVersion", decision.getPolicyVersion());
		item.put("decision", decision.getDecisionType());
		item.put("selectedQuestion", snapshotQuestion(decision.getSelectedQuestionReference()));
		item.put("triggeringResponseRevisionId", decision.getTriggeringAnswerReference());
		item.put("explanationCode", decision.getExplanationCode());
		item.put("createdAt", decision.getCreatedAt());
		return item;
	}

	private Map<String, Object> snapshotState(AssessmentStateHistory history) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("sequence", history.getTransitionSequence());
		item.put("fromStatus", history.getFromStatus());
		item.put("toStatus", history.getToStatus());
		item.put("reasonCode", history.getReasonCode());
		item.put("changedAt", history.getChangedAt());
		return item;
	}

	private Map<String, Object> snapshotCoverage(AssessmentDomainCoverage coverage) {
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("domain", coverage.getDomainCode());
		item.put("status", coverage.getCoverageStatus());
		item.put("resolvedQuestionCount", coverage.getResolvedQuestionCount());
		item.put("applicableQuestionCount", coverage.getApplicableQuestionCount());
		item.put("updatedAt", coverage.getUpdatedAt());
		return item;
	}

	private Map<String, Object> snapshotQuestion(QuestionReference reference) {
		if (reference == null) {
			return null;
		}
		Map<String, Object> item = new LinkedHashMap<>();
		item.put("questionId", reference.questionId());
		item.put("questionnaireCode", reference.questionnaireCode());
		item.put("questionnaireVersion", reference.questionnaireVersion());
		return item;
	}

	private String sha256(String payload) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(payload.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}
}
