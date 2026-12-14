package in.neurodetect.assessment.screening;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.client.IdentityAccessClient;
import in.neurodetect.assessment.client.IdentityAccessClient.ChildView;
import in.neurodetect.assessment.client.IdentityAccessClient.DoctorCaseItem;

import in.neurodetect.assessment.assessment.AnswerCorrectionRequest;
import in.neurodetect.assessment.assessment.AnswerSource;
import in.neurodetect.assessment.assessment.AnswerStatus;
import in.neurodetect.assessment.assessment.AnswerSubmissionRequest;
import in.neurodetect.assessment.assessment.Assessment;
import in.neurodetect.assessment.assessment.AssessmentRepository;
import in.neurodetect.assessment.assessment.AssessmentResponse;
import in.neurodetect.assessment.assessment.AssessmentResponseRepository;
import in.neurodetect.assessment.assessment.AssessmentService;
import in.neurodetect.assessment.assessment.AssessmentStatus;
import in.neurodetect.assessment.assessment.IntakeRequest;
import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.assessment.ResponseRecordStatus;
import in.neurodetect.assessment.assessment.RoutingOutcomeResponse;
import in.neurodetect.assessment.assessment.StartAssessmentRequest;
import in.neurodetect.assessment.assessment.StartAssessmentResponse;
import in.neurodetect.assessment.assessment.SubmitAssessmentRequest;
import in.neurodetect.assessment.exception.ApiException;
import in.neurodetect.assessment.questionbank.QuestionOption;
import in.neurodetect.assessment.routing.DecisionType;
import in.neurodetect.assessment.routing.QuestionBankRoutingPolicyProvider;
import in.neurodetect.assessment.routing.QuestionReference;
import in.neurodetect.assessment.screening.DeterministicScoringEngine.ScoringCalculationResult;
import in.neurodetect.assessment.screening.ScreeningDtos.DoctorReviewItemDto;
import in.neurodetect.assessment.screening.ScreeningDtos.DoctorScreeningReviewDetailDto;
import in.neurodetect.assessment.screening.ScreeningDtos.DoctorScreeningReviewRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.NextQuestionResponse;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningResponseDto;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningResultDto;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningSessionResponse;
import in.neurodetect.assessment.screening.ScreeningDtos.StartScreeningSessionRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.SubmitResponseRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ScreeningSessionService {

	private final AssessmentRepository assessmentRepository;
	private final AssessmentResponseRepository responseRepository;
	private final AssessmentService assessmentService;
	private final DeterministicScoringEngine scoringEngine;
	private final ScreeningResultRepository resultRepository;
	private final DoctorScreeningReviewRepository doctorReviewRepository;
	private final IdentityAccessClient identityClient;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private in.neurodetect.assessment.questionbank.QuestionBankGateway questionBankGateway;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private in.neurodetect.assessment.ai.AiModelPredictionClient aiModelPredictionClient;

	public ScreeningSessionService(
			AssessmentRepository assessmentRepository,
			AssessmentResponseRepository responseRepository,
			AssessmentService assessmentService,
			DeterministicScoringEngine scoringEngine,
			ScreeningResultRepository resultRepository,
			DoctorScreeningReviewRepository doctorReviewRepository,
			IdentityAccessClient identityClient) {
		this.assessmentRepository = assessmentRepository;
		this.responseRepository = responseRepository;
		this.assessmentService = assessmentService;
		this.scoringEngine = scoringEngine;
		this.resultRepository = resultRepository;
		this.doctorReviewRepository = doctorReviewRepository;
		this.identityClient = identityClient;
	}

	public void verifyPatientAccess(Jwt jwt, UUID patientId) {
		if (jwt == null) {
			return;
		}
		String role = applicationRole(jwt);
		if ("ADMIN".equals(role)) {
			return;
		}
		if ("DOCTOR".equals(role)) {
			return;
		}
		if ("PARENT".equals(role)) {
			List<ChildView> children = identityClient.getParentChildren(jwt.getTokenValue());
			boolean ownsChild = children.stream().anyMatch(c -> c.id().equals(patientId));
			if (!ownsChild) {
				throw new AccessDeniedException("Access denied: You are not authorized for this child's assessment.");
			}
			return;
		}
		throw new AccessDeniedException("Access denied: Unauthorized role.");
	}

	private String applicationRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (!(realmAccess instanceof Map<?, ?> realm) || !(realm.get("roles") instanceof List<?> roles)) {
			throw new AccessDeniedException("Application role missing");
		}
		List<String> appRoles = roles.stream().filter(String.class::isInstance).map(String.class::cast).map(String::toUpperCase)
				.filter(role -> List.of("PARENT", "DOCTOR", "ADMIN").contains(role)).toList();
		if (appRoles.contains("ADMIN")) return "ADMIN";
		if (appRoles.contains("DOCTOR")) return "DOCTOR";
		if (appRoles.contains("PARENT")) return "PARENT";
		throw new AccessDeniedException("Application role missing");
	}

	public ScreeningSessionResponse startSession(StartScreeningSessionRequest request) {
		return startSession(null, request);
	}

	public ScreeningSessionResponse startSession(Jwt jwt, StartScreeningSessionRequest request) {
		verifyPatientAccess(jwt, request.patientId());

		// Idempotency: If an active/in-progress session already exists for this patient, return it
		List<AssessmentStatus> activeStatuses = List.of(
				AssessmentStatus.INTAKE_IN_PROGRESS,
				AssessmentStatus.IN_PROGRESS,
				AssessmentStatus.PAUSED,
				AssessmentStatus.READY_TO_SUBMIT);
		String selectedQuestionnaireCode = request.questionnaireCode() == null
				|| request.questionnaireCode().isBlank()
						? QuestionBankRoutingPolicyProvider.DEFAULT_QUESTIONNAIRE
						: request.questionnaireCode().trim().toUpperCase(Locale.ROOT);
		Optional<Assessment> existing = assessmentRepository
				.findFirstByParticipantReferenceAndStatusInOrderByCreatedAtDesc(
						request.patientId(), activeStatuses);
		if (existing.isPresent()) {
			Integer activeVersion = existing.get().getQuestionnaireVersions().get(selectedQuestionnaireCode);
			if (activeVersion == null && selectedQuestionnaireCode.equals(existing.get().getPinnedPolicyId())) {
				activeVersion = existing.get().getPinnedPolicyVersion();
			}
			if (activeVersion == null
					|| (request.questionnaireVersion() != null
							&& !request.questionnaireVersion().equals(activeVersion))) {
				throw new ApiException(
						"ACTIVE_SCREENING_USES_DIFFERENT_INSTRUMENT",
						"An active screening already exists for this child using a different instrument or published version. Resume it or finish it before starting another.",
						HttpStatus.CONFLICT);
			}
			return toSessionResponse(existing.get());
		}

		StartAssessmentResponse started = assessmentService.startAssessment(
				new StartAssessmentRequest(
						request.patientId(),
						selectedQuestionnaireCode,
						request.questionnaireVersion()));

		// Save initial intake context so questions can be presented immediately
		int ageMonths = request.ageMonths() != null ? request.ageMonths() : 36;
		int firstConcernAge = Math.min(ageMonths, 18);
		String district = request.district() != null ? request.district() : "Primary Care Region";
		Set<PresentingConcern> concerns = (request.presentingConcerns() != null && !request.presentingConcerns().isEmpty())
				? request.presentingConcerns()
				: Set.of(PresentingConcern.SOCIAL_COMMUNICATION);

		assessmentService.saveIntake(
				started.assessmentId(),
				new IntakeRequest(
						ageMonths,
						district,
						firstConcernAge,
						concerns,
						started.assessmentVersion()));

		Assessment assessment = findAssessment(started.assessmentId());
		return toSessionResponse(assessment);
	}

	@Transactional(readOnly = true)
	public ScreeningSessionResponse getSession(UUID id) {
		return getSession(null, id);
	}

	@Transactional(readOnly = true)
	public ScreeningSessionResponse getSession(Jwt jwt, UUID id) {
		Assessment assessment = findAssessment(id);
		verifyPatientAccess(jwt, assessment.getParticipantReference());
		return toSessionResponse(assessment);
	}

	public NextQuestionResponse getNextQuestion(UUID id) {
		return getNextQuestion(null, id);
	}

	public NextQuestionResponse getNextQuestion(Jwt jwt, UUID id) {
		Assessment assessment = findAssessment(id);
		verifyPatientAccess(jwt, assessment.getParticipantReference());
		if (assessment.getStatus() == AssessmentStatus.SUBMITTED) {
			return new NextQuestionResponse(
					id,
					assessment.getStatus().name(),
					DecisionType.ASSESSMENT_COMPLETED.name(),
					null, null, 0, null, null, List.of(), true);
		}

		RoutingOutcomeResponse outcome = assessmentService.getCurrentQuestion(id);
		boolean isCompleted = outcome.decision() == DecisionType.ASSESSMENT_COMPLETED
				|| outcome.assessmentStatus() == AssessmentStatus.SUBMITTED
				|| outcome.assessmentStatus() == AssessmentStatus.READY_TO_SUBMIT;

		if (outcome.question() == null) {
			return new NextQuestionResponse(
					id,
					outcome.assessmentStatus().name(),
					outcome.decision().name(),
					null, null, 0,
					null, null, List.of(), isCompleted);
		}

		List<String> options = outcome.question().options() != null
				? outcome.question().options().stream().map(QuestionOption::label).toList()
				: List.of("Yes", "No");

		return new NextQuestionResponse(
				id,
				outcome.assessmentStatus().name(),
				outcome.decision().name(),
				outcome.question().questionId(),
				outcome.question().questionnaireCode(),
				outcome.question().questionnaireVersion(),
				outcome.question().text(),
				outcome.question().responseFormat(),
				options,
				false);
	}

	public ScreeningResponseDto saveOrUpdateResponse(UUID id, String questionId, SubmitResponseRequest request) {
		return saveOrUpdateResponse(null, id, questionId, request);
	}

	public ScreeningResponseDto saveOrUpdateResponse(Jwt jwt, UUID id, String questionId, SubmitResponseRequest request) {
		Assessment assessment = findAssessment(id);
		verifyPatientAccess(jwt, assessment.getParticipantReference());
		if (assessment.getStatus() == AssessmentStatus.SUBMITTED) {
			throw new ApiException(
					"ASSESSMENT_ALREADY_SUBMITTED",
					"Cannot modify responses in a submitted screening.",
					HttpStatus.CONFLICT);
		}

		AnswerSource source = AnswerSource.CAREGIVER_SELECTED;
		if ("CAREGIVER_TYPED".equalsIgnoreCase(request.answerSource())) {
			source = AnswerSource.CAREGIVER_TYPED;
		} else if ("SPEECH_CONFIRMED".equalsIgnoreCase(request.answerSource())) {
			source = AnswerSource.SPEECH_CONFIRMED;
		}

		String idempotencyKey = request.idempotencyKey() != null && !request.idempotencyKey().isBlank()
				? request.idempotencyKey()
				: UUID.randomUUID().toString();

		// Check if active response already exists for this question (Back-navigation update!)
		Optional<AssessmentResponse> existing = responseRepository
				.findFirstByAssessmentIdAndQuestionIdAndRecordStatus(id, questionId, ResponseRecordStatus.ACTIVE);

		if (existing.isPresent()) {
			assessmentService.correctAnswer(
					id,
					existing.get().getAnswerId(),
					new AnswerCorrectionRequest(
							AnswerStatus.ANSWERED,
							request.answerValue(),
							request.originalResponseText(),
							source,
							idempotencyKey,
							assessment.getOptimisticLockVersion()));
		} else {
			QuestionReference qRef = assessment.getCurrentQuestionReference();
			if (qRef == null || !qRef.questionId().equals(questionId)) {
				throw new ApiException(
						"NO_CURRENT_QUESTION",
						"The response does not match the current question in this screening.",
						HttpStatus.CONFLICT);
			}
			assessmentService.submitAnswer(
					id,
					new AnswerSubmissionRequest(
							questionId,
							qRef.questionnaireCode(),
							qRef.questionnaireVersion(),
							AnswerStatus.ANSWERED,
							request.answerValue(),
							request.originalResponseText(),
							source,
							idempotencyKey,
							assessment.getOptimisticLockVersion()));
		}

		AssessmentResponse latest = responseRepository
				.findFirstByAssessmentIdAndQuestionIdAndRecordStatus(id, questionId, ResponseRecordStatus.ACTIVE)
				.orElseThrow(() -> new ApiException("RESPONSE_NOT_FOUND", "Saved response not found", HttpStatus.INTERNAL_SERVER_ERROR));
		return toResponseDto(latest);
	}

	public ScreeningResultDto completeSession(UUID id) {
		return completeSession(null, id);
	}

	public ScreeningResultDto completeSession(Jwt jwt, UUID id) {
		Assessment assessment = findAssessment(id);
		verifyPatientAccess(jwt, assessment.getParticipantReference());
		if (assessment.getStatus() != AssessmentStatus.SUBMITTED) {
			if (assessment.getStatus() == AssessmentStatus.IN_PROGRESS || assessment.getStatus() == AssessmentStatus.PAUSED) {
				assessment.changeStatus(AssessmentStatus.READY_TO_SUBMIT);
				assessmentRepository.saveAndFlush(assessment);
			}
			String submitKey = "SUBMIT-" + assessment.getId();
			assessmentService.submitAssessment(id, new SubmitAssessmentRequest(submitKey, assessment.getOptimisticLockVersion()));
			assessment = findAssessment(id);
		}

		return getOrCreateResult(assessment);
	}

	@Transactional(readOnly = true)
	public ScreeningResultDto getResult(UUID id) {
		return getResult(null, id);
	}

	@Transactional(readOnly = true)
	public ScreeningResultDto getResult(Jwt jwt, UUID id) {
		Assessment assessment = findAssessment(id);
		verifyPatientAccess(jwt, assessment.getParticipantReference());
		return getOrCreateResult(assessment);
	}

	@Transactional(readOnly = true)
	public List<ScreeningSessionResponse> listPatientScreenings(UUID patientId) {
		return listPatientScreenings(null, patientId);
	}

	@Transactional(readOnly = true)
	public List<ScreeningSessionResponse> listPatientScreenings(Jwt jwt, UUID patientId) {
		verifyPatientAccess(jwt, patientId);
		return assessmentRepository.findByParticipantReferenceOrderByCreatedAtDesc(patientId).stream()
				.map(this::toSessionResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public DoctorScreeningReviewDetailDto getDoctorReviewDetail(UUID sessionId) {
		Assessment assessment = findAssessment(sessionId);
		ScreeningResultDto result = getOrCreateResult(assessment);
		List<ScreeningResponseDto> responses = responseRepository
				.findByAssessmentIdAndRecordStatusOrderByAnsweredAtAscRevisionNumberAsc(sessionId, ResponseRecordStatus.ACTIVE)
				.stream()
				.map(this::toResponseDto)
				.toList();
		List<DoctorReviewItemDto> reviews = doctorReviewRepository
				.findBySession_IdOrderByReviewedAtDesc(sessionId)
				.stream()
				.map(r -> new DoctorReviewItemDto(
						r.getId(),
						r.getDoctorReference(),
						r.getDoctorName(),
						r.getClinicalNotes(),
						r.getReviewDecision(),
						r.getReviewedAt()))
				.toList();

		QuestionReference qRef = assessment.getCurrentQuestionReference();
		String qCode = qRef != null ? qRef.questionnaireCode() : null;
		Integer qVer = qRef != null ? qRef.questionnaireVersion() : null;

		return new DoctorScreeningReviewDetailDto(
				assessment.getId(),
				assessment.getParticipantReference(),
				assessment.getStatus().name(),
				assessment.getCreatedAt(),
				assessment.getSubmittedAt(),
				qCode,
				qVer,
				result,
				responses,
				reviews);
	}

	public DoctorScreeningReviewDetailDto submitDoctorReview(
			UUID sessionId,
			String doctorRef,
			DoctorScreeningReviewRequest request) {
		Assessment assessment = findAssessment(sessionId);
		DoctorScreeningReview review = new DoctorScreeningReview(
				assessment,
				doctorRef != null ? doctorRef : "DOCTOR_CLINICAL_STAFF",
				request.doctorName() != null ? request.doctorName() : "Reviewing Physician",
				request.clinicalNotes(),
				request.reviewDecision());
		doctorReviewRepository.save(review);

		Optional<ScreeningResult> resultOpt = resultRepository.findBySession_Id(sessionId);
		resultOpt.ifPresent(r -> {
			r.setClinicianReviewStatus("REVIEWED");
			resultRepository.save(r);
		});

		// Forward Doctor CORRECT / OVERRIDE verdict to ai-model-service so it enters Admin's Qwen fine-tuning queue
		if (aiModelPredictionClient != null && request.clinicalNotes() != null) {
			String notes = request.clinicalNotes();
			String verdict = notes.contains("AI_VERDICT: OVERRIDE") ? "OVERRIDE" : "CORRECT";
			String aiPred = "NORMAL";
			String docCat = "NORMAL";
			var mPred = java.util.regex.Pattern.compile("AI_PREDICTED:\\s*([A-Z_]+)").matcher(notes);
			if (mPred.find()) aiPred = mPred.group(1);
			var mDoc = java.util.regex.Pattern.compile("DOCTOR_VERIFIED:\\s*([A-Z_]+)").matcher(notes);
			if (mDoc.find()) docCat = mDoc.group(1);
			aiModelPredictionClient.recordDoctorFeedback(
					assessment.getId(),
					assessment.getAgeMonths(),
					aiPred,
					null,
					verdict,
					docCat,
					notes);
		}

		return getDoctorReviewDetail(sessionId);
	}

	private ScreeningResultDto getOrCreateResult(Assessment assessment) {
		Optional<ScreeningResult> existing = resultRepository.findBySession_Id(assessment.getId());
		if (existing.isPresent()) {
			return toResultDto(existing.get());
		}

		List<AssessmentResponse> responses = responseRepository
				.findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(assessment.getId());
		ScoringCalculationResult calc = scoringEngine.calculate(assessment, responses);

		ScreeningResult sr = new ScreeningResult(
				assessment,
				calc.scoringVersion(),
				calc.score(),
				calc.interpretation(),
				calc.clinicalSummary(),
				calc.domainScoresJson(),
				"UNREVIEWED",
				assessment.getSubmittedAt() != null ? assessment.getSubmittedAt() : Instant.now());
		sr = resultRepository.save(sr);
		return toResultDto(sr);
	}

	private Assessment findAssessment(UUID id) {
		return assessmentRepository.findById(id)
				.orElseThrow(() -> new ApiException("ASSESSMENT_NOT_FOUND", "Screening session not found", HttpStatus.NOT_FOUND));
	}

	private ScreeningSessionResponse toSessionResponse(Assessment a) {
		long answeredCount = responseRepository.countByAssessmentIdAndRecordStatus(a.getId(), ResponseRecordStatus.ACTIVE);
		QuestionReference ref = a.getCurrentQuestionReference();
		String qId = ref != null ? ref.questionId() : null;
		String qCode = ref != null ? ref.questionnaireCode() : null;
		Integer qVer = ref != null ? ref.questionnaireVersion() : null;

		return new ScreeningSessionResponse(
				a.getId(),
				a.getParticipantReference(),
				a.getStatus().name(),
				qId,
				qCode,
				qVer,
				answeredCount,
				a.getCreatedAt(),
				a.getSubmittedAt(),
				a.getUpdatedAt());
	}

	private ScreeningResponseDto toResponseDto(AssessmentResponse r) {
		String promptText = null;
		if (questionBankGateway != null && r.getQuestionId() != null && r.getQuestionnaireCode() != null) {
			try {
				var q = questionBankGateway.getQuestion(
						new QuestionReference(r.getQuestionId(), r.getQuestionnaireCode(), r.getQuestionnaireVersion()),
						"en");
				if (q != null && q.text() != null && !q.text().isBlank()) {
					promptText = q.text();
				}
			} catch (Exception ignored) {
				// Leave null if question bank lookup fails
			}
		}
		return new ScreeningResponseDto(
				r.getId(),
				r.getAssessmentId(),
				r.getQuestionId(),
				r.getQuestionnaireCode(),
				r.getQuestionnaireVersion(),
				promptText,
				r.getAnswerStatus().name(),
				r.getNormalizedAnswer(),
				r.getOriginalResponseText(),
				r.getAnsweredAt());
	}

	private ScreeningResultDto toResultDto(ScreeningResult r) {
		return new ScreeningResultDto(
				r.getId(),
				r.getSession().getId(),
				r.getScoringVersion(),
				r.getScore(),
				r.getInterpretation(),
				r.getClinicalSummary(),
				r.getDomainScoresJson(),
				r.getClinicianReviewStatus(),
				r.getCompletedAt(),
				ScreeningDtos.CLINICAL_DISCLAIMER);
	}
}
