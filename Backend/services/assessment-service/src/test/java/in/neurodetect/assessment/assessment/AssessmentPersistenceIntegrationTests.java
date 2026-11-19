package in.neurodetect.assessment.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.neurodetect.assessment.exception.ApiException;
import in.neurodetect.assessment.routing.DecisionType;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

class AssessmentPersistenceIntegrationTests extends PostgreSqlIntegrationTest {

	private final AssessmentService assessmentService;
	private final AssessmentResponseRepository responseRepository;
	private final QuestionPresentationRepository presentationRepository;
	private final RoutingDecisionRepository decisionRepository;
	private final AssessmentStateHistoryRepository stateHistoryRepository;
	private final AssessmentSnapshotRepository snapshotRepository;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	AssessmentPersistenceIntegrationTests(
			AssessmentService assessmentService,
			AssessmentResponseRepository responseRepository,
			QuestionPresentationRepository presentationRepository,
			RoutingDecisionRepository decisionRepository,
			AssessmentStateHistoryRepository stateHistoryRepository,
			AssessmentSnapshotRepository snapshotRepository,
			JdbcTemplate jdbcTemplate) {
		this.assessmentService = assessmentService;
		this.responseRepository = responseRepository;
		this.presentationRepository = presentationRepository;
		this.decisionRepository = decisionRepository;
		this.stateHistoryRepository = stateHistoryRepository;
		this.snapshotRepository = snapshotRepository;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void createsAssessmentPinsVersionsAndPersistsIntake() {
		StartAssessmentResponse started = assessmentService.startAssessment(
				new StartAssessmentRequest(UUID.randomUUID()));

		assertThat(started.status()).isEqualTo(AssessmentStatus.INTAKE_IN_PROGRESS);
		assertThat(started.clinicalPolicyStatus().name()).isEqualTo("SYNTHETIC_TEST_ONLY");
		assertThat(started.questionnaireVersions())
				.extracting(PinnedQuestionnaireResponse::questionnaireCode)
				.containsExactly(
						"DEV_ADHD_FIXTURE", "DEV_ASD_FIXTURE", "DEV_COMBINED_FIXTURE", "DEV_COMMON_FIXTURE");

		RoutingOutcomeResponse outcome = saveSocialIntake(started);
		AssessmentResponseView stored = assessmentService.getAssessment(started.assessmentId());

		assertThat(outcome.question().questionId()).isEqualTo("DEV-COMMON-001");
		assertThat(stored.ageMonths()).isEqualTo(60);
		assertThat(stored.district()).isEqualTo("Pune");
		assertThat(stored.firstConcernAgeMonths()).isEqualTo(36);
		assertThat(stored.presentingConcerns()).containsExactly(PresentingConcern.SOCIAL_COMMUNICATION);
		assertThat(stateHistoryRepository.findByAssessmentIdOrderByTransitionSequence(started.assessmentId()))
				.extracting(AssessmentStateHistory::getToStatus)
				.containsExactly("CREATED", "INTAKE_IN_PROGRESS", "IN_PROGRESS");
	}

	@Test
	void atomicallyStoresAnswerPresentationRoutingAndCoverage() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse current = saveSocialIntake(started);

		AnswerSubmissionResponse answer = answer(current, "NO", "persistence-answer-1");

		assertThat(answer.revisionNumber()).isEqualTo(1);
		assertThat(answer.routingOutcome().question().questionId()).isEqualTo("DEV-COMMON-002");
		assertThat(responseRepository.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(
				started.assessmentId())).hasSize(1);
		assertThat(presentationRepository.findByAssessmentIdOrderByPresentationSequence(
				started.assessmentId()))
				.extracting(QuestionPresentation::getPresentationStatus)
				.containsExactly(PresentationStatus.ANSWERED, PresentationStatus.PRESENTED);
		assertThat(decisionRepository.findByAssessmentIdOrderByDecisionSequence(started.assessmentId()))
				.hasSize(2);
		assertThat(assessmentService.getProgress(started.assessmentId()).domainCoverage())
				.isNotEmpty();
	}

	@Test
	void pauseAndResumeReloadsTheSamePersistedQuestion() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse first = saveSocialIntake(started);
		AssessmentResponseView paused = assessmentService.pause(
				started.assessmentId(), new VersionedActionRequest(first.assessmentVersion()));

		AssessmentResponseView reloaded = assessmentService.getAssessment(started.assessmentId());
		RoutingOutcomeResponse resumed = assessmentService.resume(
				started.assessmentId(), new VersionedActionRequest(paused.assessmentVersion()));

		assertThat(reloaded.status()).isEqualTo(AssessmentStatus.PAUSED);
		assertThat(reloaded.currentQuestion().questionId()).isEqualTo("DEV-COMMON-001");
		assertThat(resumed.assessmentStatus()).isEqualTo(AssessmentStatus.IN_PROGRESS);
		assertThat(resumed.question().questionId()).isEqualTo("DEV-COMMON-001");
	}

	@Test
	void correctionPreservesRevisionsAndInvalidatesDownstreamData() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse first = saveSocialIntake(started);
		AnswerSubmissionResponse firstAnswer = answer(first, "NO", "correction-original-1");
		AnswerSubmissionResponse secondAnswer = answer(
				firstAnswer.routingOutcome(), "NO", "correction-downstream-2");

		AnswerSubmissionResponse corrected = assessmentService.correctAnswer(
				started.assessmentId(),
				firstAnswer.answerId(),
				new AnswerCorrectionRequest(
						AnswerStatus.ANSWERED,
						"YES",
						null,
						AnswerSource.CAREGIVER_SELECTED,
						"correction-revision-2",
						secondAnswer.routingOutcome().assessmentVersion()));

		List<AssessmentResponse> revisions = responseRepository
				.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(started.assessmentId());
		assertThat(revisions).hasSize(3);
		assertThat(revisions.stream().filter(item -> item.getAnswerId().equals(firstAnswer.answerId())))
				.extracting(AssessmentResponse::getRevisionNumber)
				.containsExactlyInAnyOrder(1, 2);
		assertThat(revisions).extracting(AssessmentResponse::getRecordStatus)
				.contains(ResponseRecordStatus.SUPERSEDED, ResponseRecordStatus.INVALIDATED, ResponseRecordStatus.ACTIVE);
		assertThat(corrected.revisionNumber()).isEqualTo(2);
		assertThat(corrected.routingOutcome().question().questionId()).isEqualTo("DEV-COMMON-002");
		assertThat(decisionRepository.findByAssessmentIdOrderByDecisionSequence(started.assessmentId()))
				.hasSize(4);
	}

	@Test
	void duplicateAnswerRetryDoesNotCreateAnotherResponseOrDecision() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse current = saveSocialIntake(started);
		AnswerSubmissionRequest request = answerRequest(current, "NO", "idempotent-answer-key");
		AnswerSubmissionResponse first = assessmentService.submitAnswer(started.assessmentId(), request);
		long decisionCount = decisionRepository.findByAssessmentIdOrderByDecisionSequence(
				started.assessmentId()).size();

		AnswerSubmissionResponse retried = assessmentService.submitAnswer(started.assessmentId(), request);

		assertThat(retried.answerId()).isEqualTo(first.answerId());
		assertThat(responseRepository.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(
				started.assessmentId())).hasSize(1);
		assertThat(decisionRepository.findByAssessmentIdOrderByDecisionSequence(started.assessmentId()))
				.hasSize((int) decisionCount);
		assertThatThrownBy(() -> assessmentService.submitAnswer(
				started.assessmentId(),
				new AnswerSubmissionRequest(
						current.question().questionId(),
						current.question().questionnaireCode(),
						current.question().questionnaireVersion(),
						AnswerStatus.ANSWERED,
						"YES",
						null,
						AnswerSource.CAREGIVER_SELECTED,
						"idempotent-answer-key",
						current.assessmentVersion())))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("IDEMPOTENCY_KEY_CONFLICT"));
	}

	@Test
	void skipRemainsDistinctAndProducesInsufficientInformation() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse current = saveSocialIntake(started);
		for (int index = 0; index < 3; index++) {
			current = answer(current, "NO", "skip-core-" + index).routingOutcome();
		}
		assertThat(current.question().questionId()).isEqualTo("DEV-ASD-001");

		AnswerSubmissionResponse skipped = assessmentService.skipQuestion(
				started.assessmentId(),
				new SkipQuestionRequest(
						current.question().questionId(),
						current.question().questionnaireCode(),
						current.question().questionnaireVersion(),
						"skip-asd-question",
						current.assessmentVersion()));

		assertThat(skipped.routingOutcome().decision()).isEqualTo(DecisionType.INSUFFICIENT_INFORMATION);
		assertThat(skipped.routingOutcome().assessmentStatus())
				.isEqualTo(AssessmentStatus.INSUFFICIENT_INFORMATION);
		assertThat(responseRepository.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(
				started.assessmentId()).getLast().getAnswerStatus()).isEqualTo(AnswerStatus.SKIPPED);
	}

	@Test
	void syntheticEscalationIsClearlySeparatedFromClinicalScoring() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse current = saveSocialIntake(started);
		current = answer(current, "NO", "escalation-core-1").routingOutcome();
		current = answer(current, "NO", "escalation-core-2").routingOutcome();
		AnswerSubmissionResponse safety = answer(current, "YES", "escalation-synthetic-trigger");

		assertThat(safety.routingOutcome().decision())
				.isEqualTo(DecisionType.CLINICAL_ESCALATION_REQUIRED);
		assertThat(safety.routingOutcome().routingReason())
				.isEqualTo("SYNTHETIC_ESCALATION_TEST_TRIGGERED");
	}

	@Test
	void submissionIsIdempotentAndSnapshotIsDatabaseImmutable() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse outcome = completeSocialAssessment(started);
		SubmitAssessmentRequest request = new SubmitAssessmentRequest(
				"snapshot-submit-key", outcome.assessmentVersion());

		SubmissionResponse first = assessmentService.submitAssessment(started.assessmentId(), request);
		SubmissionResponse retry = assessmentService.submitAssessment(started.assessmentId(), request);

		assertThat(first.status()).isEqualTo(AssessmentStatus.SUBMITTED);
		assertThat(first.snapshotSha256()).hasSize(64);
		assertThat(retry.snapshotId()).isEqualTo(first.snapshotId());
		assertThat(snapshotRepository.findByAssessmentId(started.assessmentId())).isPresent();
		assertThatThrownBy(() -> jdbcTemplate.update(
				"update assessment_snapshots set snapshot_payload = ? where id = ?",
				"{}",
				first.snapshotId()))
				.isInstanceOf(DataAccessException.class);
		assertThatThrownBy(() -> assessmentService.correctAnswer(
				started.assessmentId(),
				UUID.randomUUID(),
				new AnswerCorrectionRequest(
						AnswerStatus.ANSWERED,
						"NO",
						null,
						AnswerSource.CAREGIVER_SELECTED,
						"post-submit-correction",
						first.assessmentVersion())))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("INVALID_ASSESSMENT_STATE"));
	}

	@Test
	void staleAssessmentVersionIsRejected() {
		StartAssessmentResponse started = start();
		RoutingOutcomeResponse current = saveSocialIntake(started);

		assertThatThrownBy(() -> assessmentService.pause(
				started.assessmentId(), new VersionedActionRequest(current.assessmentVersion() - 1)))
				.isInstanceOfSatisfying(ApiException.class,
						exception -> assertThat(exception.getCode()).isEqualTo("ASSESSMENT_VERSION_CONFLICT"));
	}

	private StartAssessmentResponse start() {
		return assessmentService.startAssessment(new StartAssessmentRequest(null));
	}

	private RoutingOutcomeResponse saveSocialIntake(StartAssessmentResponse started) {
		return assessmentService.saveIntake(
				started.assessmentId(),
				new IntakeRequest(
						60,
						" Pune ",
						36,
						Set.of(PresentingConcern.SOCIAL_COMMUNICATION),
						started.assessmentVersion()));
	}

	private AnswerSubmissionResponse answer(
			RoutingOutcomeResponse current,
			String value,
			String idempotencyKey) {
		return assessmentService.submitAnswer(
				current.assessmentId(), answerRequest(current, value, idempotencyKey));
	}

	private AnswerSubmissionRequest answerRequest(
			RoutingOutcomeResponse current,
			String value,
			String idempotencyKey) {
		return new AnswerSubmissionRequest(
				current.question().questionId(),
				current.question().questionnaireCode(),
				current.question().questionnaireVersion(),
				AnswerStatus.ANSWERED,
				value,
				null,
				AnswerSource.CAREGIVER_SELECTED,
				idempotencyKey,
				current.assessmentVersion());
	}

	private RoutingOutcomeResponse completeSocialAssessment(StartAssessmentResponse started) {
		RoutingOutcomeResponse current = saveSocialIntake(started);
		AtomicInteger sequence = new AtomicInteger();
		while (current.decision() == DecisionType.NEXT_QUESTION) {
			current = answer(
					current,
					"NO",
					"complete-answer-" + started.assessmentId() + "-" + sequence.incrementAndGet())
					.routingOutcome();
		}
		assertThat(current.decision()).isEqualTo(DecisionType.ASSESSMENT_COMPLETED);
		return current;
	}
}
