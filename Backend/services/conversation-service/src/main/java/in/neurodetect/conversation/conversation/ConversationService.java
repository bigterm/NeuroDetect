package in.neurodetect.conversation.conversation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import in.neurodetect.conversation.assessmentclient.AssessmentClient;
import in.neurodetect.conversation.assessmentclient.AssessmentClientException;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.ProgressResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.Question;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmissionResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmitCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.VersionedCommand;
import in.neurodetect.conversation.candidate.CandidateAnswer;
import in.neurodetect.conversation.conversation.ConversationApiModels.CandidateActionRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.CandidateAnswerView;
import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationSummaryResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.DomainProgress;
import in.neurodetect.conversation.conversation.ConversationApiModels.IntakeField;
import in.neurodetect.conversation.conversation.ConversationApiModels.IntakeResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.LifecycleRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessagePageResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessageRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessageView;
import in.neurodetect.conversation.conversation.ConversationApiModels.NextAction;
import in.neurodetect.conversation.conversation.ConversationApiModels.OptionView;
import in.neurodetect.conversation.conversation.ConversationApiModels.ProgressResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.QuestionView;
import in.neurodetect.conversation.conversation.ConversationApiModels.StartConversationRequest;
import in.neurodetect.conversation.conversation.ConversationApiModels.StructuredAnswer;
import in.neurodetect.conversation.conversation.ConversationApiModels.UpdatePreferencesRequest;
import in.neurodetect.conversation.conversation.ConversationStore.CompletionPlan;
import in.neurodetect.conversation.conversation.ConversationStore.ConversationSnapshot;
import in.neurodetect.conversation.conversation.ConversationStore.DraftResult;
import in.neurodetect.conversation.conversation.ConversationStore.MessageSpec;
import in.neurodetect.conversation.conversation.ConversationStore.Reservation;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.interaction.InteractionOperation;
import in.neurodetect.conversation.interaction.InteractionStatus;
import in.neurodetect.conversation.llm.AnswerInterpretation;
import in.neurodetect.conversation.llm.AnswerInterpretationService;
import in.neurodetect.conversation.llm.InterpretationType;
import in.neurodetect.conversation.message.MessageRole;
import in.neurodetect.conversation.message.MessageType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class ConversationService {

	private static final Set<String> ALLOWED_CONCERNS = Set.of(
			"SOCIAL_COMMUNICATION",
			"PEER_INTERACTION",
			"ATTENTION_CONCENTRATION",
			"HYPERACTIVITY_IMPULSIVITY",
			"ROUTINES_REPETITIVE_BEHAVIOUR",
			"SENSORY_BEHAVIOUR",
			"MULTIPLE_CONCERNS",
			"NOT_SURE");

	private final ConversationStore store;
	private final AssessmentClient assessmentClient;
	private final AnswerInterpretationService interpretationService;

	public ConversationService(
			ConversationStore store,
			AssessmentClient assessmentClient,
			AnswerInterpretationService interpretationService) {
		this.store = store;
		this.assessmentClient = assessmentClient;
		this.interpretationService = interpretationService;
	}

	public ConversationResponse start(StartConversationRequest request) {
		String language = validateLanguage(request.language());
		InteractionMode interactionMode = validateInteractionMode(request.interactionMode());
		String clientRequestId = request.clientRequestId().trim();
		String fingerprint = fingerprint(
				"START",
				request.assessmentId(),
				request.participantReference(),
				request.questionnaireCode(),
				request.questionnaireVersion(),
				language,
				interactionMode.name());
		Reservation reservation = store.reserveStart(
				clientRequestId, fingerprint, request.participantReference(), language, interactionMode);
		if (reservation.interactionStatus() == InteractionStatus.COMPLETED) {
			return store.readResponse(reservation, ConversationResponse.class);
		}
		if (reservation.interactionStatus() == InteractionStatus.TERMINAL_FAILURE) {
			throw storedFailure(reservation);
		}

		AssessmentView assessment;
		if (reservation.assessmentId() == null) {
			if (!reservation.newlyCreated()
					&& !"START_CONNECTION_FAILED".equals(reservation.failureCode())) {
				store.markFailure(
						reservation.interactionId(),
						"START_RECONCILIATION_REQUIRED",
						false,
						false);
				throw startReconciliationRequired();
			}
			try {
				if (request.assessmentId() == null) {
					StartResult started = assessmentClient.start(new StartCommand(
							request.participantReference(),
							request.questionnaireCode(),
							request.questionnaireVersion()));
					validateStartResult(started);
					reservation = store.linkAssessment(
							reservation.interactionId(),
							started.assessmentId(),
							started.status(),
							started.assessmentVersion());
					assessment = assessmentClient.get(started.assessmentId());
				}
				else {
					assessment = assessmentClient.get(request.assessmentId());
					reservation = store.linkAssessment(
							reservation.interactionId(),
							assessment.assessmentId(),
							assessment.status(),
							assessment.assessmentVersion());
				}
			}
			catch (AssessmentClientException exception) {
				handleStartFailure(reservation, exception);
				throw exception;
			}
		}
		else {
			assessment = assessmentClient.get(reservation.assessmentId());
		}

		CompletionPlan plan = initialPlan(reservation.language(), assessment);
		return store.complete(reservation.interactionId(), plan);
	}

	public ConversationSummaryResponse get(UUID conversationId) {
		ConversationSnapshot conversation = store.get(conversationId);
		return new ConversationSummaryResponse(
				conversation.conversationId(),
				conversation.assessmentId(),
				conversation.participantReference(),
				conversation.status(),
				conversation.assessmentStatus(),
				conversation.language(),
				conversation.assessmentVersion() == null ? 0 : conversation.assessmentVersion(),
				conversation.submissionReference(),
				conversation.createdAt(),
				conversation.updatedAt(),
				conversation.lastMessageAt(),
				conversation.completedAt(),
				conversation.interactionMode().name());
	}

	public ConversationResponse updatePreferences(UUID conversationId, UpdatePreferencesRequest request) {
		String nextLang = (request.language() != null && !request.language().isBlank())
				? validateLanguage(request.language())
				: null;
		InteractionMode nextMode = (request.interactionMode() != null && !request.interactionMode().isBlank())
				? validateInteractionMode(request.interactionMode())
				: null;
		store.updatePreferences(conversationId, nextLang, nextMode);
		return current(conversationId);
	}

	public ConversationResponse current(UUID conversationId) {
		ConversationSnapshot conversation = requireLinked(store.get(conversationId));
		AssessmentView assessment = assessmentClient.get(conversation.assessmentId());
		if ("INTAKE_IN_PROGRESS".equals(assessment.status())) {
			String prompt = intakePrompt(conversation);
			return ephemeral(
					conversation,
					assessment.status(),
					assessment.assessmentVersion(),
					NextAction.AWAIT_USER_INPUT,
					prompt,
					MessageType.INTAKE_QUESTION,
					null,
					isDevelopmentOnly(assessment.clinicalPolicyStatus()));
		}
		if ("SUBMITTED".equals(assessment.status())) {
			return ephemeral(
					conversation,
					assessment.status(),
					assessment.assessmentVersion(),
					NextAction.SUBMITTED,
					"The assessment workflow has been submitted. This is not a diagnosis.",
					MessageType.COMPLETION_NOTICE,
					null,
					isDevelopmentOnly(assessment.clinicalPolicyStatus()));
		}
		RoutingOutcome outcome = "en".equalsIgnoreCase(conversation.language())
				? assessmentClient.currentQuestion(conversation.assessmentId())
				: assessmentClient.currentQuestion(conversation.assessmentId(), conversation.language());
		if (outcome == null) {
			outcome = assessmentClient.currentQuestion(conversation.assessmentId());
		}
		return currentFromOutcome(conversation, outcome);
	}

	public ConversationResponse message(UUID conversationId, MessageRequest request) {
		return switch (request.inputType()) {
			case INTAKE_RESPONSE -> intake(conversationId, request);
			case STRUCTURED_ANSWER -> answer(conversationId, request);
			case FREE_TEXT -> freeText(conversationId, request);
			case USER_COMMAND -> userCommand(conversationId, request);
		};
	}

	public MessagePageResponse messages(UUID conversationId, int page, int size) {
		if (page < 0 || size < 1 || size > 100) {
			throw invalid("Page must be zero or greater and size must be between 1 and 100.");
		}
		return store.messages(conversationId, page, size);
	}

	public ProgressResponse progress(UUID conversationId) {
		ConversationSnapshot conversation = requireLinked(store.get(conversationId));
		ProgressResult progress = assessmentClient.progress(conversation.assessmentId());
		boolean furtherResponses = Set.of("IN_PROGRESS", "INTAKE_IN_PROGRESS").contains(progress.status());
		boolean resumable = "PAUSED".equals(progress.status());
		return new ProgressResponse(
				conversationId,
				conversation.assessmentId(),
				progress.status(),
				progress.presentedQuestionCount(),
				progress.activeResponseCount(),
				progress.domainCoverage().stream()
						.map(domain -> new DomainProgress(
								domain.domain(),
								domain.status(),
								domain.resolvedQuestionCount(),
								domain.applicableQuestionCount()))
						.toList(),
				furtherResponses,
				resumable,
				progress.assessmentVersion());
	}

	public ConversationResponse pause(UUID conversationId, LifecycleRequest request) {
		String fingerprint = fingerprint("PAUSE", conversationId);
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.PAUSE,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			if (!"PAUSED".equals(assessment.status())) {
				if (!"IN_PROGRESS".equals(assessment.status())) {
					throw invalidState("Only an in-progress conversation can be paused.");
				}
				VersionedCommand command = preparedOrCreate(
						reservation,
						new VersionedCommand(assessment.assessmentVersion()),
						VersionedCommand.class);
				assessment = assessmentClient.pause(reservation.assessmentId(), command);
			}
			return store.complete(reservation.interactionId(), new CompletionPlan(
					assessment.status(),
					assessment.assessmentVersion(),
					isDevelopmentOnly(assessment.clinicalPolicyStatus()),
					NextAction.PAUSED,
					null,
					null,
					messageSpec(MessageRole.ASSISTANT, MessageType.SYSTEM_NOTICE,
							"The conversation is paused. Confirmed assessment answers have been preserved.",
							reservation.language(), null),
					false,
					null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	public ConversationResponse resume(UUID conversationId, LifecycleRequest request) {
		String fingerprint = fingerprint("RESUME", conversationId);
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.RESUME,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			RoutingOutcome outcome;
			if ("PAUSED".equals(assessment.status())) {
				VersionedCommand command = preparedOrCreate(
						reservation,
						new VersionedCommand(assessment.assessmentVersion()),
						VersionedCommand.class);
				outcome = assessmentClient.resume(reservation.assessmentId(), command);
			}
			else if ("IN_PROGRESS".equals(assessment.status())) {
				outcome = assessmentClient.currentQuestion(reservation.assessmentId());
			}
			else {
				throw invalidState("The assessment cannot be resumed from its current state.");
			}
			return store.complete(reservation.interactionId(), planFromOutcome(
					reservation.language(), outcome, null, false, null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	public ConversationResponse submit(UUID conversationId, LifecycleRequest request) {
		String fingerprint = fingerprint("SUBMIT", conversationId);
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.SUBMIT,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			SubmitCommand command = preparedOrCreate(
					reservation,
					new SubmitCommand(reservation.upstreamIdempotencyKey(), assessment.assessmentVersion()),
					SubmitCommand.class);
			SubmissionResult submission = assessmentClient.submit(reservation.assessmentId(), command);
			return store.complete(reservation.interactionId(), new CompletionPlan(
					submission.status(),
					submission.assessmentVersion(),
					isDevelopmentOnly(assessment.clinicalPolicyStatus()),
					NextAction.SUBMITTED,
					null,
					null,
					messageSpec(MessageRole.ASSISTANT, MessageType.COMPLETION_NOTICE,
							"The assessment workflow has been submitted. This completion state is not a diagnosis.",
							reservation.language(), null),
					false,
					submission.snapshotId()));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}

	public void delete(UUID conversationId) {
		store.delete(conversationId);
	}

	private ConversationResponse intake(UUID conversationId, MessageRequest request) {
		IntakeResponse intake = request.intake();
		if (intake == null) {
			throw invalid("An intake response is required.");
		}
		ValidatedIntake value = validateIntake(intake);
		String fingerprint = fingerprint(
				"INTAKE", conversationId, intake.field(), value.integerValue(), value.textValue(),
				new TreeSet<>(value.values()));
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.INTAKE,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		DraftResult draft = store.applyIntakeDraft(
				reservation.interactionId(),
				intake.field(),
				value.integerValue(),
				value.textValue(),
				value.values(),
				value.visibleText());
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			if (!draft.complete()) {
				return store.complete(reservation.interactionId(), new CompletionPlan(
						assessment.status(),
						assessment.assessmentVersion(),
						isDevelopmentOnly(assessment.clinicalPolicyStatus()),
						NextAction.AWAIT_USER_INPUT,
						null,
						null,
						messageSpec(MessageRole.ASSISTANT, MessageType.INTAKE_QUESTION,
								intakePrompt(draft.conversation()), reservation.language(), null),
						false,
						null));
			}

			RoutingOutcome outcome;
			if (!"INTAKE_IN_PROGRESS".equals(assessment.status())) {
				outcome = assessmentClient.currentQuestion(reservation.assessmentId());
			}
			else {
				ConversationSnapshot values = draft.conversation();
				IntakeCommand command = preparedOrCreate(
						reservation,
						new IntakeCommand(
								values.draftAgeMonths(),
								values.draftDistrict(),
								values.draftFirstConcernAgeMonths(),
								values.draftPresentingConcerns(),
								assessment.assessmentVersion()),
						IntakeCommand.class);
				outcome = "en".equalsIgnoreCase(reservation.language())
						? assessmentClient.saveIntake(reservation.assessmentId(), command)
						: assessmentClient.saveIntake(reservation.assessmentId(), command, reservation.language());
			}
			return store.complete(reservation.interactionId(), planFromOutcome(
					reservation.language(), outcome, null, true, null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	private ConversationResponse answer(UUID conversationId, MessageRequest request) {
		StructuredAnswer answer = request.answer();
		if (answer == null || request.questionId() == null || request.questionnaireVersion() == null) {
			throw invalid("Question ID, questionnaire version, and a structured answer are required.");
		}
		if (request.questionnaireVersion() < 1) {
			throw invalid("Questionnaire version must be positive.");
		}
		String answerStatus = answer.answerStatus() == null ? "ANSWERED" : answer.answerStatus();
		if (!Set.of("ANSWERED", "NOT_APPLICABLE", "UNRESOLVED").contains(answerStatus)) {
			throw invalid("The structured answer status is not supported by this endpoint.");
		}
		if ("ANSWERED".equals(answerStatus) && (answer.optionCode() == null || answer.optionCode().isBlank())) {
			throw invalid("A permitted option code is required for an answered question.");
		}
		if (!"ANSWERED".equals(answerStatus) && answer.optionCode() != null) {
			throw invalid("Non-answered response states must not include an option code.");
		}

		String fingerprint = fingerprint(
				"ANSWER",
				conversationId,
				request.questionId(),
				request.questionnaireVersion(),
				answerStatus,
				answer.optionCode());
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.ANSWER,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AnswerCommand command;
			String visibleAnswer;
			if (reservation.upstreamRequestPayload() != null) {
				command = store.readUpstreamPayload(reservation, AnswerCommand.class);
				visibleAnswer = command.normalizedAnswer() == null ? command.answerStatus() : command.normalizedAnswer();
			}
			else {
				AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
				if (!"IN_PROGRESS".equals(assessment.status())) {
					throw invalidState("The conversation is not accepting assessment answers.");
				}
				RoutingOutcome current = assessmentClient.currentQuestion(reservation.assessmentId());
				Question question = current.question();
				if (question == null || !request.questionId().equals(question.questionId())) {
					throw new ApiException(
							"INCORRECT_QUESTION",
							"The answer does not match the current assessment question.",
							HttpStatus.CONFLICT);
				}
				if (request.questionnaireVersion() != question.questionnaireVersion()) {
					throw new ApiException(
							"INCORRECT_QUESTION_VERSION",
							"The answer does not match the pinned questionnaire version.",
							HttpStatus.CONFLICT);
				}
				if ("ANSWERED".equals(answerStatus)) {
					var selected = question.options().stream()
							.filter(option -> option.code().equals(answer.optionCode()))
							.findFirst()
							.orElseThrow(() -> new ApiException(
									"INVALID_ANSWER",
									"The answer is not one of the permitted response options.",
									HttpStatus.BAD_REQUEST));
					visibleAnswer = selected.label();
				}
				else {
					visibleAnswer = answerStatus;
				}
				command = new AnswerCommand(
						question.questionId(),
						question.questionnaireCode(),
						question.questionnaireVersion(),
						answerStatus,
						"ANSWERED".equals(answerStatus) ? answer.optionCode() : null,
						null,
						"CAREGIVER_SELECTED",
						reservation.upstreamIdempotencyKey(),
						current.assessmentVersion());
				reservation = store.prepareUpstream(reservation.interactionId(), store.write(command));
			}
			AnswerResult result = "en".equalsIgnoreCase(reservation.language())
					? assessmentClient.submitAnswer(reservation.assessmentId(), command)
					: assessmentClient.submitAnswer(reservation.assessmentId(), command, reservation.language());
			MessageSpec userMessage = messageSpec(
					MessageRole.USER,
					MessageType.USER_ANSWER,
					visibleAnswer,
					reservation.language(),
					command.questionId(),
					command.questionnaireCode(),
					command.questionnaireVersion());
			return store.complete(reservation.interactionId(), planFromOutcome(
					reservation.language(), result.routingOutcome(), userMessage, false, null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	public ConversationResponse confirm(UUID conversationId, CandidateActionRequest request) {
		if (request.clientRequestId() == null || request.clientRequestId().isBlank()) {
			throw invalid("clientRequestId must not be blank.");
		}
		String fingerprint = fingerprint(
				"CONFIRM_CANDIDATE",
				conversationId,
				request.candidateId() == null ? "ACTIVE" : request.candidateId());
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.CONFIRM_CANDIDATE,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			CandidateAnswer candidate = store.requirePendingCandidate(conversationId, request.candidateId());
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			if (!"IN_PROGRESS".equals(assessment.status())) {
				throw invalidState("Candidate answer can only be confirmed for an active in-progress assessment.");
			}
			RoutingOutcome current = assessmentClient.currentQuestion(reservation.assessmentId());
			Question question = current.question();
			if (question == null || !candidate.getQuestionId().equals(question.questionId())) {
				throw new ApiException(
						"INCORRECT_QUESTION",
						"The candidate answer does not match the current assessment question.",
						HttpStatus.CONFLICT);
			}
			if (candidate.getQuestionnaireVersion() != question.questionnaireVersion()) {
				throw new ApiException(
						"INCORRECT_QUESTION_VERSION",
						"The candidate answer does not match the pinned questionnaire version.",
						HttpStatus.CONFLICT);
			}

			AnswerCommand command = preparedOrCreate(
					reservation,
					new AnswerCommand(
							question.questionId(),
							question.questionnaireCode(),
							question.questionnaireVersion(),
							"ANSWERED",
							candidate.getProposedOptionCode(),
							candidate.getRawUserText(),
							"CAREGIVER_TYPED",
							reservation.upstreamIdempotencyKey(),
							current.assessmentVersion()),
					AnswerCommand.class);

			AnswerResult result = "en".equalsIgnoreCase(reservation.language())
					? assessmentClient.submitAnswer(reservation.assessmentId(), command)
					: assessmentClient.submitAnswer(reservation.assessmentId(), command, reservation.language());
			store.confirmCandidate(candidate.getId(), reservation.interactionId());

			MessageSpec userMessage = messageSpec(
					MessageRole.USER,
					MessageType.USER_ANSWER,
					candidate.getRawUserText(),
					reservation.language(),
					command.questionId(),
					command.questionnaireCode(),
					command.questionnaireVersion());

			return store.complete(reservation.interactionId(), planFromOutcome(
					reservation.language(), result.routingOutcome(), userMessage, false, null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	public ConversationResponse reject(UUID conversationId, CandidateActionRequest request) {
		if (request.clientRequestId() == null || request.clientRequestId().isBlank()) {
			throw invalid("clientRequestId must not be blank.");
		}
		String fingerprint = fingerprint(
				"REJECT_CANDIDATE",
				conversationId,
				request.candidateId() == null ? "ACTIVE" : request.candidateId());
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.REJECT_CANDIDATE,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			CandidateAnswer candidate = store.requirePendingCandidate(conversationId, request.candidateId());
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			if (!"IN_PROGRESS".equals(assessment.status())) {
				throw invalidState("Candidate answer can only be rejected for an active in-progress assessment.");
			}
			RoutingOutcome current = assessmentClient.currentQuestion(reservation.assessmentId());
			Question question = current.question();

			store.rejectCandidate(candidate.getId(), reservation.interactionId());

			MessageSpec userMessage = messageSpec(
					MessageRole.USER,
					MessageType.USER_COMMAND,
					"REJECT",
					reservation.language(),
					question);

			MessageSpec assistant = messageSpec(
					MessageRole.ASSISTANT,
					MessageType.CLARIFICATION,
					"Understood. The proposed answer was discarded. Please select one of the options below or rephrase your answer.",
					reservation.language(),
					question);

			return store.complete(reservation.interactionId(), new CompletionPlan(
					assessment.status(),
					assessment.assessmentVersion(),
					isDevelopmentOnly(current.clinicalPolicyStatus()),
					NextAction.AWAIT_USER_INPUT,
					questionView(question),
					userMessage,
					assistant,
					false,
					null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	private ConversationResponse freeText(UUID conversationId, MessageRequest request) {
		if (request.text() == null || request.text().isBlank()) {
			throw invalid("Free-text input must not be blank.");
		}
		String fingerprint = fingerprint("FREE_TEXT", conversationId, request.text());
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.FREE_TEXT,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			if (!"IN_PROGRESS".equals(assessment.status())) {
				throw invalidState("Free-text answer interpretation is available only for an active question.");
			}
			RoutingOutcome current = assessmentClient.currentQuestion(reservation.assessmentId());
			Question question = current.question();
			QuestionView questionView = questionView(question);
			MessageSpec user = messageSpec(
					MessageRole.USER, MessageType.USER_ANSWER, request.text().trim(),
					reservation.language(), question);

			AnswerInterpretation interpretation = interpretationService.interpret(
					question, request.text().trim(), reservation.language());

			return switch (interpretation.interpretationType()) {
				case CANDIDATE_ANSWER -> {
					CandidateAnswerView candidateView = store.saveCandidate(
							conversationId,
							reservation.assessmentId(),
							question.questionId(),
							question.questionnaireCode(),
							question.questionnaireVersion(),
							interpretation.candidateOptionCode(),
							interpretation.candidateOptionLabel(),
							interpretation.detectedLanguage(),
							request.text().trim(),
							reservation.interactionId());

					String proposalText = formatProposalText(
							interpretation.candidateOptionLabel(),
							interpretation.candidateOptionCode(),
							interpretation.detectedLanguage());

					MessageSpec assistant = messageSpec(
							MessageRole.ASSISTANT,
							MessageType.CANDIDATE_PROPOSAL,
							proposalText,
							interpretation.detectedLanguage(),
							question);

					yield store.complete(reservation.interactionId(), new CompletionPlan(
							assessment.status(),
							assessment.assessmentVersion(),
							isDevelopmentOnly(current.clinicalPolicyStatus()),
							NextAction.AWAIT_USER_CONFIRMATION,
							questionView,
							user,
							assistant,
							false,
							null,
							candidateView));
				}
				case NEEDS_CLARIFICATION -> {
					MessageSpec assistant = messageSpec(
							MessageRole.ASSISTANT,
							MessageType.CLARIFICATION,
							interpretation.clarificationText(),
							interpretation.detectedLanguage(),
							question);
					yield store.complete(reservation.interactionId(), new CompletionPlan(
							assessment.status(),
							assessment.assessmentVersion(),
							isDevelopmentOnly(current.clinicalPolicyStatus()),
							NextAction.AWAIT_USER_INPUT,
							questionView,
							user,
							assistant,
							false,
							null));
				}
				case SAFETY_REVIEW_NEEDED -> {
					MessageSpec assistant = messageSpec(
							MessageRole.ASSISTANT,
							MessageType.SYSTEM_NOTICE,
							interpretation.clarificationText(),
							interpretation.detectedLanguage(),
							question);
					yield store.complete(reservation.interactionId(), new CompletionPlan(
							assessment.status(),
							assessment.assessmentVersion(),
							isDevelopmentOnly(current.clinicalPolicyStatus()),
							NextAction.CLINICAL_REVIEW_REQUIRED,
							questionView,
							user,
							assistant,
							false,
							null));
				}
				case USER_COMMAND -> {
					MessageSpec assistant = messageSpec(
							MessageRole.ASSISTANT,
							MessageType.SYSTEM_NOTICE,
							"Command '" + interpretation.command() + "' recognized. Please choose from the displayed options or use lifecycle actions.",
							interpretation.detectedLanguage(),
							question);
					yield store.complete(reservation.interactionId(), new CompletionPlan(
							assessment.status(),
							assessment.assessmentVersion(),
							isDevelopmentOnly(current.clinicalPolicyStatus()),
							NextAction.AWAIT_USER_INPUT,
							questionView,
							user,
							assistant,
							false,
							null));
				}
				case UNMAPPABLE -> {
					MessageSpec assistant = messageSpec(
							MessageRole.ASSISTANT,
							MessageType.CLARIFICATION,
							interpretation.clarificationText(),
							interpretation.detectedLanguage(),
							question);
					yield store.complete(reservation.interactionId(), new CompletionPlan(
							assessment.status(),
							assessment.assessmentVersion(),
							isDevelopmentOnly(current.clinicalPolicyStatus()),
							NextAction.AWAIT_USER_INPUT,
							questionView,
							user,
							assistant,
							false,
							null));
				}
			};
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	private String formatProposalText(String label, String code, String language) {
		if ("hi".equalsIgnoreCase(language)) {
			return "आपके उत्तर का अर्थ '" + label + "' (" + code + ") समझा गया है। क्या यह सही है? कृपया पुष्टि करें ('CONFIRM') या सुधारें।";
		}
		if ("hi-Latn".equalsIgnoreCase(language)) {
			return "Aapke uttar ka matlab '" + label + "' (" + code + ") samjha gaya hai. Kya yeh sahi hai? Kripya confirm karein ya clarify karein.";
		}
		return "I understood your response as: \"" + label + "\" (" + code + "). Please confirm if this is correct (type CONFIRM or click confirm), or reply to clarify.";
	}

	private ConversationResponse userCommand(UUID conversationId, MessageRequest request) {
		String cmd = request.command() == null ? "" : request.command().trim().toUpperCase(java.util.Locale.ROOT);
		if ("CONFIRM".equals(cmd)) {
			return confirm(conversationId, new CandidateActionRequest(request.clientRequestId(), null));
		}
		if ("REJECT".equals(cmd)) {
			return reject(conversationId, new CandidateActionRequest(request.clientRequestId(), null));
		}
		if (!"HELP".equals(cmd)) {
			throw invalid("The supported message commands are HELP, CONFIRM, and REJECT. Use the lifecycle endpoints to pause or resume.");
		}
		String fingerprint = fingerprint("USER_COMMAND", conversationId, "HELP");
		Reservation reservation = store.reserve(
				conversationId,
				request.clientRequestId().trim(),
				InteractionOperation.USER_COMMAND,
				fingerprint);
		ConversationResponse completed = completed(reservation);
		if (completed != null) {
			return completed;
		}
		try {
			AssessmentView assessment = assessmentClient.get(requireAssessment(reservation));
			RoutingOutcome outcome = "INTAKE_IN_PROGRESS".equals(assessment.status())
					? null
					: assessmentClient.currentQuestion(reservation.assessmentId());
			Question question = outcome == null ? null : outcome.question();
			MessageSpec user = messageSpec(
					MessageRole.USER, MessageType.USER_COMMAND, "HELP", reservation.language(), question);
			String help = question == null
					? "Please answer the displayed intake prompt. Required intake data is validated by Assessment Service."
					: "Please choose one of the displayed structured options or describe your child's behavior in English, Hindi, or Hinglish.";
			return store.complete(reservation.interactionId(), new CompletionPlan(
					assessment.status(),
					assessment.assessmentVersion(),
					isDevelopmentOnly(assessment.clinicalPolicyStatus()),
					"PAUSED".equals(assessment.status()) ? NextAction.PAUSED : NextAction.AWAIT_USER_INPUT,
					questionView(question),
					user,
					messageSpec(MessageRole.ASSISTANT, MessageType.SYSTEM_NOTICE,
							help, reservation.language(), question),
					false,
					null));
		}
		catch (AssessmentClientException exception) {
			handleMutationFailure(reservation, exception);
			throw exception;
		}
		catch (ApiException exception) {
			store.markFailure(reservation.interactionId(), exception.getCode(), false, true);
			throw exception;
		}
	}


	private CompletionPlan initialPlan(String language, AssessmentView assessment) {
		if ("INTAKE_IN_PROGRESS".equals(assessment.status())) {
			return new CompletionPlan(
					assessment.status(),
					assessment.assessmentVersion(),
					isDevelopmentOnly(assessment.clinicalPolicyStatus()),
					NextAction.AWAIT_USER_INPUT,
					null,
					null,
					messageSpec(MessageRole.ASSISTANT, MessageType.INTAKE_QUESTION,
							"Please enter the child's age (years and months).", language, null),
					false,
					null);
		}
		if ("SUBMITTED".equals(assessment.status())) {
			return new CompletionPlan(
					assessment.status(), assessment.assessmentVersion(),
					isDevelopmentOnly(assessment.clinicalPolicyStatus()), NextAction.SUBMITTED, null, null,
					messageSpec(MessageRole.ASSISTANT, MessageType.COMPLETION_NOTICE,
							"The assessment workflow has already been submitted. This state is not a diagnosis.",
							language, null), false, null);
		}
		RoutingOutcome outcome = assessmentClient.currentQuestion(assessment.assessmentId());
		return planFromOutcome(language, outcome, null, false, null);
	}

	private CompletionPlan planFromOutcome(
			String language,
			RoutingOutcome outcome,
			MessageSpec userMessage,
			boolean clearDraft,
			UUID submissionReference) {
		Question question = outcome.question();
		MessageType type;
		NextAction action;
		String text;
		switch (outcome.decision()) {
			case "NEXT_QUESTION" -> {
				type = MessageType.QUESTION;
				action = NextAction.AWAIT_USER_INPUT;
				text = requireQuestionText(question);
			}
			case "CLARIFICATION_REQUIRED" -> {
				type = MessageType.CLARIFICATION;
				action = NextAction.AWAIT_USER_INPUT;
				text = requireQuestionText(question);
			}
			case "ASSESSMENT_COMPLETED" -> {
				type = MessageType.COMPLETION_NOTICE;
				action = NextAction.READY_TO_SUBMIT;
				text = "The configured assessment questions are complete and ready for submission. This is not a diagnosis.";
			}
			case "INSUFFICIENT_INFORMATION" -> {
				type = MessageType.SYSTEM_NOTICE;
				action = NextAction.INSUFFICIENT_INFORMATION;
				text = "The assessment does not currently contain enough confirmed information to continue.";
			}
			case "CLINICAL_ESCALATION_REQUIRED" -> {
				type = MessageType.SYSTEM_NOTICE;
				action = NextAction.CLINICAL_REVIEW_REQUIRED;
				text = clinicalSafetyMessage(language);
			}
			default -> throw new ApiException(
					"INVALID_UPSTREAM_RESPONSE",
					"Assessment Service returned an unknown routing decision.",
					HttpStatus.BAD_GATEWAY);
		}
		return new CompletionPlan(
				outcome.assessmentStatus(),
				outcome.assessmentVersion(),
				isDevelopmentOnly(outcome.clinicalPolicyStatus()),
				action,
				questionView(question),
				userMessage,
				messageSpec(MessageRole.ASSISTANT, type, text,
						question == null ? language : question.language(), question),
				clearDraft,
				submissionReference);
	}

	private String clinicalSafetyMessage(String language) {
		if ("hi".equalsIgnoreCase(language)) {
			return "इस स्क्रीनिंग को यहीं रोकें और किसी स्वास्थ्य पेशेवर से संपर्क करें। यदि किसी को अभी तत्काल खतरा है, तो स्थानीय आपातकालीन सेवाओं से संपर्क करें। यह चैट वास्तविक समय में निगरानी में नहीं है। आपके पुष्ट उत्तर सुरक्षित हैं और चिकित्सकीय समीक्षा के लिए भेजे जा सकते हैं।";
		}
		if ("hi-Latn".equalsIgnoreCase(language)) {
			return "Screening ko yahin rok kar kisi health professional se sampark karein. Agar abhi kisi ko turant khatra hai, to local emergency services se sampark karein. Yeh chat real time me monitor nahi hoti. Aapke confirm kiye gaye jawab save hain aur clinical review ke liye bheje ja sakte hain.";
		}
		return "Please stop this screening and contact a healthcare professional. If anyone is in immediate danger, contact local emergency services now. This chat is not monitored in real time. Your confirmed answers are saved and can be submitted for clinical follow-up.";
	}

	private ConversationResponse currentFromOutcome(ConversationSnapshot conversation, RoutingOutcome outcome) {
		CompletionPlan plan = planFromOutcome(conversation.language(), outcome, null, false, null);
		MessageView existing = store.existingQuestionMessage(conversation.conversationId(), plan.question());
		MessageView message = (existing != null && conversation.language().equalsIgnoreCase(existing.language()))
				? existing
				: new MessageView(
						existing == null ? null : existing.id(),
						existing == null ? 0 : existing.sequenceNumber(),
						"ASSISTANT", plan.assistantMessage().type().name(),
						plan.assistantMessage().text(), plan.assistantMessage().language(),
						plan.assistantMessage().questionId(), plan.assistantMessage().questionnaireCode(),
						plan.assistantMessage().questionnaireVersion(),
						existing == null ? null : existing.createdAt());
		CandidateAnswerView candidateView = store.getActiveCandidate(conversation.conversationId());
		NextAction nextAction = "PAUSED".equals(outcome.assessmentStatus())
				? NextAction.PAUSED
				: (candidateView != null ? NextAction.AWAIT_USER_CONFIRMATION : plan.nextAction());
		return new ConversationResponse(
				conversation.conversationId(),
				conversation.assessmentId(),
				conversation.status(),
				outcome.assessmentStatus(),
				conversation.language(),
				nextAction,
				message,
				plan.question(),
				candidateView,
				outcome.assessmentVersion(),
				conversation.submissionReference(),
				plan.developmentOnly(),
				conversation.interactionMode().name());
	}

	private ConversationResponse ephemeral(
			ConversationSnapshot conversation,
			String assessmentStatus,
			long assessmentVersion,
			NextAction action,
			String text,
			MessageType type,
			Question question,
			boolean developmentOnly) {
		return new ConversationResponse(
				conversation.conversationId(), conversation.assessmentId(), conversation.status(),
				assessmentStatus, conversation.language(), action,
				new MessageView(null, 0, "ASSISTANT", type.name(), text, conversation.language(),
						question == null ? null : question.questionId(),
						question == null ? null : question.questionnaireCode(),
						question == null ? null : question.questionnaireVersion(), null),
				questionView(question), null, assessmentVersion, conversation.submissionReference(), developmentOnly,
				conversation.interactionMode().name());
	}

	private <T> T preparedOrCreate(Reservation reservation, T proposed, Class<T> type) {
		if (reservation.upstreamRequestPayload() != null) {
			return store.readUpstreamPayload(reservation, type);
		}
		store.prepareUpstream(reservation.interactionId(), store.write(proposed));
		return proposed;
	}

	private ConversationResponse completed(Reservation reservation) {
		if (reservation.interactionStatus() == InteractionStatus.COMPLETED) {
			return store.readResponse(reservation, ConversationResponse.class);
		}
		if (reservation.interactionStatus() == InteractionStatus.TERMINAL_FAILURE) {
			throw storedFailure(reservation);
		}
		return null;
	}

	private void handleStartFailure(Reservation reservation, AssessmentClientException exception) {
		if (reservation.assessmentId() != null) {
			store.markFailure(reservation.interactionId(), exception.getCode(), true, false);
			return;
		}
		if (exception.isOutcomeUnknown() || "INVALID_UPSTREAM_RESPONSE".equals(exception.getCode())) {
			store.markFailure(
					reservation.interactionId(),
					"START_RECONCILIATION_REQUIRED",
					false,
					false);
			throw startReconciliationRequired();
		}
		boolean connectionFailure = "ASSESSMENT_SERVICE_UNAVAILABLE".equals(exception.getCode());
		store.markFailure(
				reservation.interactionId(),
				connectionFailure ? "START_CONNECTION_FAILED" : exception.getCode(),
				connectionFailure,
				!connectionFailure);
	}

	private void handleMutationFailure(Reservation reservation, AssessmentClientException exception) {
		boolean retryable = exception.getStatus().is5xxServerError();
		store.markFailure(reservation.interactionId(), exception.getCode(), retryable, !retryable);
	}

	private ApiException storedFailure(Reservation reservation) {
		if ("START_RECONCILIATION_REQUIRED".equals(reservation.failureCode())) {
			return startReconciliationRequired();
		}
		return new ApiException(
				reservation.failureCode() == null ? "INVALID_CONVERSATION_STATE" : reservation.failureCode(),
				"The original request reached a terminal failure and cannot be replayed automatically.",
				HttpStatus.CONFLICT);
	}

	private ApiException startReconciliationRequired() {
		return new ApiException(
				"START_RECONCILIATION_REQUIRED",
				"Assessment creation may have completed, but Assessment Service has no idempotent creation lookup. The request will not be repeated automatically.",
				HttpStatus.SERVICE_UNAVAILABLE);
	}

	private ValidatedIntake validateIntake(IntakeResponse intake) {
		return switch (intake.field()) {
			case AGE_MONTHS -> {
				Integer months = parseAgeMonths(intake.integerValue(), intake.textValue());
				if (months == null || months < 0 || months > 216) {
					throw invalid("Child's age must be between 0 and 18 years (0 to 216 months).");
				}
				String displayAge = formatAgeYearsAndMonths(months);
				yield new ValidatedIntake(months, null, Set.of(), displayAge);
			}
			case FIRST_CONCERN_AGE_MONTHS -> {
				Integer months = parseAgeMonths(intake.integerValue(), intake.textValue());
				if (months == null || months < 0 || months > 216) {
					throw invalid("First-concern age must be between 0 and 18 years (0 to 216 months).");
				}
				String displayAge = formatAgeYearsAndMonths(months);
				yield new ValidatedIntake(months, null, Set.of(), displayAge);
			}
			case DISTRICT -> {
				if (intake.textValue() == null || intake.textValue().isBlank()) {
					throw invalid("District must not be blank.");
				}
				String district = intake.textValue().trim();
				yield new ValidatedIntake(null, district, Set.of(), district);
			}
			case PRESENTING_CONCERNS -> {
				if (intake.values() == null || intake.values().isEmpty()
						|| !ALLOWED_CONCERNS.containsAll(intake.values())) {
					throw invalid("One or more presenting-concern values are invalid.");
				}
				Set<String> concerns = Set.copyOf(intake.values());
				yield new ValidatedIntake(null, null, concerns, String.join(", ", new TreeSet<>(concerns)));
			}
		};
	}

	private String intakePrompt(ConversationSnapshot conversation) {
		String lang = conversation.language();
		if ("hi".equalsIgnoreCase(lang)) {
			if (conversation.draftAgeMonths() == null) {
				return "कृपया बच्चे की आयु दर्ज करें (वर्ष और महीने)।";
			}
			if (conversation.draftDistrict() == null) {
				return "कृपया अपना जिला या क्षेत्र दर्ज करें।";
			}
			if (conversation.draftFirstConcernAgeMonths() == null) {
				return "विकासात्मक या व्यवहार संबंधी चिंताएँ पहली बार किस उम्र में देखी गईं (वर्ष और महीने)?";
			}
			if (conversation.draftPresentingConcerns().isEmpty()) {
				return "कृपया मुख्य चिंता का क्षेत्र चुनें (उदा. बोलचाल, ध्यान, सामाजिक मेलजोल)।";
			}
			return "प्रारंभिक जानकारी प्राप्त हो गई है।";
		}
		if ("hi-Latn".equalsIgnoreCase(lang)) {
			if (conversation.draftAgeMonths() == null) {
				return "Kripya bachhe ki age enter karein (years aur months me).";
			}
			if (conversation.draftDistrict() == null) {
				return "Kripya apna district ya geographical area enter karein.";
			}
			if (conversation.draftFirstConcernAgeMonths() == null) {
				return "Developmental ya behavioral concerns pehli baar kis age me notice hue (years aur months)?";
			}
			if (conversation.draftPresentingConcerns().isEmpty()) {
				return "Kripya primary concern area select karein (jaise speech, attention, social interaction).";
			}
			return "Initial details collect ho gayi hain.";
		}
		if (conversation.draftAgeMonths() == null) {
			return "Please enter the child's age (years and months).";
		}
		if (conversation.draftDistrict() == null) {
			return "Please enter the district or coarse geographical area.";
		}
		if (conversation.draftFirstConcernAgeMonths() == null) {
			return "At what age were developmental or behavioral concerns first noticed (years and months)?";
		}
		if (conversation.draftPresentingConcerns().isEmpty()) {
			return "Please select one or more areas of developmental concern (e.g. social interaction, attention, speech).";
		}
		return "Intake is ready to be validated by Assessment Service.";
	}

	static String formatAgeYearsAndMonths(int months) {
		if (months < 12) {
			return months + (months == 1 ? " month" : " months");
		}
		int years = months / 12;
		int remainingMonths = months % 12;
		if (remainingMonths == 0) {
			return years + (years == 1 ? " year" : " years");
		}
		return years + (years == 1 ? " year, " : " years, ") + remainingMonths + (remainingMonths == 1 ? " month" : " months");
	}

	static Integer parseAgeMonths(Integer integerValue, String textValue) {
		if (integerValue != null) {
			return integerValue;
		}
		if (textValue == null || textValue.isBlank()) {
			return null;
		}
		String s = textValue.trim();
		java.util.regex.Matcher mBoth = java.util.regex.Pattern
				.compile("(?i)(\\d+)\\s*(?:years?|yrs?|yr|y)[\\s,and]+(\\d+)\\s*(?:months?|mos?|mo|m)?")
				.matcher(s);
		if (mBoth.find()) {
			int y = Integer.parseInt(mBoth.group(1));
			int m = Integer.parseInt(mBoth.group(2));
			return y * 12 + m;
		}
		java.util.regex.Matcher mYears = java.util.regex.Pattern
				.compile("(?i)(\\d+(?:\\.\\d+)?)\\s*(?:years?|yrs?|yr|y)")
				.matcher(s);
		if (mYears.find()) {
			double y = Double.parseDouble(mYears.group(1));
			return (int) Math.round(y * 12);
		}
		java.util.regex.Matcher mMonths = java.util.regex.Pattern
				.compile("(?i)(\\d+)\\s*(?:months?|mos?|mo|m)")
				.matcher(s);
		if (mMonths.find()) {
			return Integer.parseInt(mMonths.group(1));
		}
		try {
			return Integer.parseInt(s);
		}
		catch (NumberFormatException ignored) {
			return null;
		}
	}

	private InteractionMode validateInteractionMode(String requested) {
		InteractionMode mode = InteractionMode.fromStringOrDefault(requested);
		if (mode == null) {
			throw new ApiException(
					"UNSUPPORTED_INTERACTION_MODE",
					"Supported interaction modes are TEXT_ONLY, TEXT_AND_AUDIO, and AUDIO_ONLY.",
					HttpStatus.BAD_REQUEST);
		}
		return mode;
	}

	private String validateLanguage(String requested) {
		SupportedLanguage language = SupportedLanguage.fromCode(requested);
		if (language == null) {
			throw new ApiException(
					"UNSUPPORTED_LANGUAGE",
					"Supported language identifiers are en, hi, and hi-Latn.",
					HttpStatus.BAD_REQUEST);
		}
		return language.code();
	}

	private void validateStartResult(StartResult result) {
		if (result == null || result.assessmentId() == null || result.status() == null
				|| result.clinicalPolicyStatus() == null || result.assessmentVersion() < 0) {
			throw new ApiException(
					"INVALID_UPSTREAM_RESPONSE",
					"Assessment Service returned incomplete creation metadata.",
					HttpStatus.BAD_GATEWAY);
		}
	}

	private ConversationSnapshot requireLinked(ConversationSnapshot conversation) {
		if (conversation.assessmentId() == null) {
			throw invalidState("The conversation is not linked to an assessment.");
		}
		return conversation;
	}

	private UUID requireAssessment(Reservation reservation) {
		if (reservation.assessmentId() == null) {
			throw invalidState("The conversation is not linked to an assessment.");
		}
		return reservation.assessmentId();
	}

	private QuestionView questionView(Question question) {
		if (question == null) {
			return null;
		}
		if (question.text() == null || question.text().isBlank()
				|| question.responseFormat() == null || question.responseFormat().isBlank()
				|| question.options() == null) {
			throw new ApiException(
					"INVALID_UPSTREAM_RESPONSE",
					"Assessment Service returned incomplete question metadata.",
					HttpStatus.BAD_GATEWAY);
		}
		return new QuestionView(
				question.questionId(),
				question.questionnaireCode(),
				question.questionnaireVersion(),
				question.responseFormat(),
				question.options().stream().map(option -> new OptionView(option.code(), option.label())).toList(),
				question.contentStatus(),
				question.voiceReadableText(),
				question.exampleText());
	}

	private String requireQuestionText(Question question) {
		if (question == null || question.text() == null || question.text().isBlank()) {
			throw new ApiException(
					"INVALID_UPSTREAM_RESPONSE",
					"Assessment Service returned a routing decision without a usable question.",
					HttpStatus.BAD_GATEWAY);
		}
		return question.text();
	}

	private MessageSpec messageSpec(
			MessageRole role,
			MessageType type,
			String text,
			String language,
			Question question) {
		return messageSpec(
				role, type, text, language,
				question == null ? null : question.questionId(),
				question == null ? null : question.questionnaireCode(),
				question == null ? null : question.questionnaireVersion());
	}

	private MessageSpec messageSpec(
			MessageRole role,
			MessageType type,
			String text,
			String language,
			String questionId,
			String questionnaireCode,
			Integer questionnaireVersion) {
		return new MessageSpec(
				role, type, text, language, questionId, questionnaireCode, questionnaireVersion);
	}

	private boolean isDevelopmentOnly(String status) {
		return "SYNTHETIC_TEST_ONLY".equals(status);
	}

	private ApiException invalid(String message) {
		return new ApiException("INVALID_INPUT", message, HttpStatus.BAD_REQUEST);
	}

	private ApiException invalidState(String message) {
		return new ApiException("INVALID_CONVERSATION_STATE", message, HttpStatus.CONFLICT);
	}

	private String fingerprint(Object... values) {
		StringBuilder canonical = new StringBuilder();
		for (Object value : values) {
			if (!canonical.isEmpty()) {
				canonical.append('\u001f');
			}
			canonical.append(Objects.toString(value, "<null>"));
		}
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private record ValidatedIntake(
			Integer integerValue,
			String textValue,
			Set<String> values,
			String visibleText) {
	}
}
