package in.neurodetect.conversation.conversation;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.conversation.candidate.CandidateAnswer;
import in.neurodetect.conversation.candidate.CandidateAnswerRepository;
import in.neurodetect.conversation.candidate.CandidateAnswerStatus;
import in.neurodetect.conversation.conversation.ConversationApiModels.CandidateAnswerView;
import in.neurodetect.conversation.conversation.ConversationApiModels.ConversationResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.IntakeField;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessagePageResponse;
import in.neurodetect.conversation.conversation.ConversationApiModels.MessageView;
import in.neurodetect.conversation.conversation.ConversationApiModels.NextAction;
import in.neurodetect.conversation.conversation.ConversationApiModels.QuestionView;
import in.neurodetect.conversation.exception.ApiException;
import in.neurodetect.conversation.interaction.ConversationInteraction;
import in.neurodetect.conversation.interaction.ConversationInteractionRepository;
import in.neurodetect.conversation.interaction.InteractionOperation;
import in.neurodetect.conversation.interaction.InteractionStatus;
import in.neurodetect.conversation.message.ChatMessage;
import in.neurodetect.conversation.message.ChatMessageRepository;
import in.neurodetect.conversation.message.MessageRole;
import in.neurodetect.conversation.message.MessageType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class ConversationStore {

	private final ConversationRepository conversationRepository;
	private final ConversationInteractionRepository interactionRepository;
	private final ChatMessageRepository messageRepository;
	private final CandidateAnswerRepository candidateAnswerRepository;
	private final JdbcTemplate jdbcTemplate;
	private final ObjectMapper objectMapper;

	public ConversationStore(
			ConversationRepository conversationRepository,
			ConversationInteractionRepository interactionRepository,
			ChatMessageRepository messageRepository,
			CandidateAnswerRepository candidateAnswerRepository,
			JdbcTemplate jdbcTemplate,
			ObjectMapper objectMapper) {
		this.conversationRepository = conversationRepository;
		this.interactionRepository = interactionRepository;
		this.messageRepository = messageRepository;
		this.candidateAnswerRepository = candidateAnswerRepository;
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
}

	@Transactional
	public Reservation reserveStart(
			String clientRequestId,
			String fingerprint,
			UUID participantReference,
			String language) {
		return reserveStart(clientRequestId, fingerprint, participantReference, language, InteractionMode.TEXT_AND_AUDIO);
	}

	@Transactional
	public Reservation reserveStart(
			String clientRequestId,
			String fingerprint,
			UUID participantReference,
			String language,
			InteractionMode interactionMode) {
		lockRequestId(clientRequestId);
		ConversationInteraction existing = interactionRepository.findByClientRequestId(clientRequestId).orElse(null);
		if (existing != null) {
			Conversation conversation = requireForUpdate(existing.getConversationId());
			validateExisting(existing, conversation.getId(), InteractionOperation.START, fingerprint);
			return resumeReservation(conversation, existing, false);
	}

		Instant now = Instant.now();
		Conversation conversation = Conversation.initializing(participantReference, language, interactionMode, now);
		conversationRepository.save(conversation);
		ConversationInteraction interaction = ConversationInteraction.create(
				conversation.getId(), clientRequestId, InteractionOperation.START, fingerprint, now);
		interactionRepository.saveAndFlush(interaction);
		conversation.beginInteraction(interaction.getId(), now);
		conversationRepository.saveAndFlush(conversation);
		return reservation(conversation, interaction, true);
}

	@Transactional
	public ConversationSnapshot updatePreferences(
			UUID conversationId,
			String language,
			InteractionMode interactionMode) {
		Conversation conversation = requireForUpdate(conversationId);
		conversation.updatePreferences(language, interactionMode, Instant.now());
		conversationRepository.saveAndFlush(conversation);
		return snapshot(conversation);
	}

	@Transactional
	public Reservation reserve(
			UUID conversationId,
			String clientRequestId,
			InteractionOperation operation,
			String fingerprint) {
		lockRequestId(clientRequestId);
		Conversation conversation = requireForUpdate(conversationId);
		ConversationInteraction existing = interactionRepository.findByClientRequestId(clientRequestId).orElse(null);
		if (existing != null) {
			validateExisting(existing, conversationId, operation, fingerprint);
			return resumeReservation(conversation, existing, false);
	}
		if (conversation.getActiveInteractionId() != null) {
			throw new ApiException(
					"CONCURRENT_MODIFICATION",
					"Another request is already being processed for this conversation.",
					HttpStatus.CONFLICT);
	}
		Instant now = Instant.now();
		ConversationInteraction interaction = ConversationInteraction.create(
				conversationId, clientRequestId, operation, fingerprint, now);
		interactionRepository.saveAndFlush(interaction);
		conversation.beginInteraction(interaction.getId(), now);
		conversationRepository.saveAndFlush(conversation);
		return reservation(conversation, interaction, true);
}

	@Transactional
	public Reservation linkAssessment(
			UUID interactionId,
			UUID assessmentId,
			String assessmentStatus,
			long assessmentVersion) {
		ConversationInteraction interaction = requireInteractionForUpdate(interactionId);
		Conversation conversation = requireForUpdate(interaction.getConversationId());
		assertActive(conversation, interactionId);
		Instant now = Instant.now();
		conversation.linkAssessment(assessmentId, assessmentStatus, assessmentVersion, now);
		interaction.recordAssessmentApplied(assessmentId, now);
		return reservation(conversation, interaction, false);
}

	@Transactional
	public Reservation prepareUpstream(UUID interactionId, String requestPayload) {
		ConversationInteraction interaction = requireInteractionForUpdate(interactionId);
		Conversation conversation = requireForUpdate(interaction.getConversationId());
		assertActive(conversation, interactionId);
		interaction.prepareUpstream(conversation.getAssessmentId(), requestPayload, Instant.now());
		return reservation(conversation, interaction, false);
}

	@Transactional
	public DraftResult applyIntakeDraft(
			UUID interactionId,
			IntakeField field,
			Integer integerValue,
			String textValue,
			Set<String> values,
			String visibleText) {
		ConversationInteraction interaction = requireInteractionForUpdate(interactionId);
		Conversation conversation = requireForUpdate(interaction.getConversationId());
		assertActive(conversation, interactionId);
		Instant now = Instant.now();
		switch (field) {
			case AGE_MONTHS -> conversation.setDraftAgeMonths(integerValue, now);
			case DISTRICT -> conversation.setDraftDistrict(textValue, now);
			case FIRST_CONCERN_AGE_MONTHS -> conversation.setDraftFirstConcernAgeMonths(integerValue, now);
			case PRESENTING_CONCERNS -> conversation.setDraftPresentingConcerns(values, now);
	}
		if (!messageRepository.existsByInteractionIdAndRoleAndMessageType(
				interactionId, MessageRole.USER, MessageType.INTAKE_RESPONSE)) {
			appendMessage(conversation, interactionId, new MessageSpec(
					MessageRole.USER,
					MessageType.INTAKE_RESPONSE,
					visibleText,
					conversation.getPreferredLanguage(),
					null,
					null,
					null), now);
	}
		return new DraftResult(snapshot(conversation), conversation.hasCompleteDraft());
}

	@Transactional
	public ConversationResponse complete(UUID interactionId, CompletionPlan plan) {
		ConversationInteraction interaction = requireInteractionForUpdate(interactionId);
		Conversation conversation = requireForUpdate(interaction.getConversationId());
		assertActive(conversation, interactionId);
		Instant now = Instant.now();
		if (plan.submissionReference() != null) {
			conversation.complete(plan.submissionReference(), plan.assessmentVersion(), now);
	}
		else {
			conversation.synchronizeAssessment(plan.assessmentStatus(), plan.assessmentVersion(), now);
	}
		if (plan.clearDraft()) {
			conversation.clearDraft(now);
	}
		if (plan.userMessage() != null
				&& !messageRepository.existsByInteractionIdAndRoleAndMessageType(
						interactionId, plan.userMessage().role(), plan.userMessage().type())) {
			appendMessage(conversation, interactionId, plan.userMessage(), now);
	}
		ChatMessage assistant = messageRepository
				.findFirstByInteractionIdAndRoleAndMessageType(
						interactionId, plan.assistantMessage().role(), plan.assistantMessage().type())
				.orElseGet(() -> appendMessage(conversation, interactionId, plan.assistantMessage(), now));
		conversation.finishInteraction(interactionId, now);
		ConversationResponse response = new ConversationResponse(
				conversation.getId(),
				conversation.getAssessmentId(),
				conversation.getStatus(),
				plan.assessmentStatus(),
				conversation.getPreferredLanguage(),
				plan.nextAction(),
				messageView(assistant),
				plan.question(),
				plan.candidateAnswer(),
				plan.assessmentVersion(),
				conversation.getSubmissionReference(),
				plan.developmentOnly(),
				conversation.getInteractionMode().name());
		interaction.complete(write(response), now);
		conversationRepository.save(conversation);
		interactionRepository.save(interaction);
		return response;
}

	@Transactional
	public void markFailure(UUID interactionId, String code, boolean retryable, boolean clearActive) {
		ConversationInteraction interaction = requireInteractionForUpdate(interactionId);
		Conversation conversation = requireForUpdate(interaction.getConversationId());
		Instant now = Instant.now();
		if (retryable) {
			interaction.retryableFailure(code, now);
	}
		else {
			interaction.terminalFailure(code, now);
	}
		if (clearActive) {
			conversation.finishInteraction(interactionId, now);
			if (interaction.getOperationType() == InteractionOperation.START
					&& conversation.getAssessmentId() == null) {
				conversation.close(now);
		}
	}
}

	@Transactional
	public CandidateAnswerView saveCandidate(
			UUID conversationId,
			UUID assessmentId,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String proposedOptionCode,
			String proposedOptionLabel,
			String detectedLanguage,
			String rawUserText,
			UUID sourceInteractionId) {
		Conversation conversation = requireForUpdate(conversationId);
		Instant now = Instant.now();
		List<CandidateAnswer> existing = candidateAnswerRepository.findPendingCandidates(conversationId);
		for (CandidateAnswer prev : existing) {
			prev.supersede(now);
			candidateAnswerRepository.save(prev);
	}
		CandidateAnswer candidate = CandidateAnswer.propose(
				conversationId, assessmentId, questionId, questionnaireCode, questionnaireVersion,
				proposedOptionCode, proposedOptionLabel, detectedLanguage, rawUserText, sourceInteractionId, now);
		candidateAnswerRepository.saveAndFlush(candidate);
		conversation.setActiveCandidateId(candidate.getId(), now);
		conversationRepository.saveAndFlush(conversation);
		return candidateView(candidate);
}

	@Transactional(readOnly = true)
	public CandidateAnswerView getActiveCandidate(UUID conversationId) {
		Conversation conversation = conversationRepository.findById(conversationId).orElse(null);
		if (conversation == null || conversation.getActiveCandidateId() == null) {
			return null;
	}
		return candidateAnswerRepository.findById(conversation.getActiveCandidateId())
				.filter(c -> c.getStatus() == CandidateAnswerStatus.PENDING_CONFIRMATION)
				.map(this::candidateView)
				.orElse(null);
}

	@Transactional
	public CandidateAnswer requirePendingCandidate(UUID conversationId, UUID candidateId) {
		Conversation conversation = requireForUpdate(conversationId);
		CandidateAnswer candidate = candidateId != null
				? candidateAnswerRepository.findByIdForUpdate(candidateId).orElse(null)
				: (conversation.getActiveCandidateId() != null
						? candidateAnswerRepository.findByIdForUpdate(conversation.getActiveCandidateId()).orElse(null)
						: null);
		if (candidate == null || !candidate.getConversationId().equals(conversationId)
				|| candidate.getStatus() != CandidateAnswerStatus.PENDING_CONFIRMATION) {
			throw new ApiException(
					"CANDIDATE_NOT_FOUND",
					"No pending candidate answer was found for this conversation.",
					HttpStatus.CONFLICT);
	}
		return candidate;
}

	@Transactional
	public void confirmCandidate(UUID candidateId, UUID interactionId) {
		CandidateAnswer candidate = candidateAnswerRepository.findByIdForUpdate(candidateId)
				.orElseThrow(() -> new IllegalStateException("Candidate answer not found"));
		Instant now = Instant.now();
		candidate.confirm(interactionId, now);
		candidateAnswerRepository.save(candidate);
		Conversation conversation = requireForUpdate(candidate.getConversationId());
		conversation.clearActiveCandidate(now);
		conversationRepository.save(conversation);
}

	@Transactional
	public void rejectCandidate(UUID candidateId, UUID interactionId) {
		CandidateAnswer candidate = candidateAnswerRepository.findByIdForUpdate(candidateId)
				.orElseThrow(() -> new IllegalStateException("Candidate answer not found"));
		Instant now = Instant.now();
		candidate.reject(interactionId, now);
		candidateAnswerRepository.save(candidate);
		Conversation conversation = requireForUpdate(candidate.getConversationId());
		conversation.clearActiveCandidate(now);
		conversationRepository.save(conversation);
}

	public CandidateAnswerView candidateView(CandidateAnswer candidate) {
		if (candidate == null) {
			return null;
	}
		return new CandidateAnswerView(
				candidate.getId(),
				candidate.getQuestionId(),
				candidate.getQuestionnaireCode(),
				candidate.getQuestionnaireVersion(),
				candidate.getProposedOptionCode(),
				candidate.getProposedOptionLabel(),
				candidate.getDetectedLanguage(),
				candidate.getStatus().name(),
				candidate.getCreatedAt());
}

	@Transactional(readOnly = true)
	public ConversationSnapshot get(UUID conversationId) {
		return snapshot(conversationRepository.findById(conversationId)
				.orElseThrow(() -> notFound()));
}

	@Transactional(readOnly = true)
	public MessagePageResponse messages(UUID conversationId, int pageNumber, int pageSize) {
		if (!conversationRepository.existsById(conversationId)) {
			throw notFound();
	}
		Page<ChatMessage> page = messageRepository.findByConversationIdOrderBySequenceNumberAsc(
				conversationId, PageRequest.of(pageNumber, pageSize));
		return new MessagePageResponse(
				pageNumber,
				pageSize,
				page.getTotalElements(),
				page.getTotalPages(),
				page.getContent().stream().map(this::messageView).toList());
}

	@Transactional(readOnly = true)
	public MessageView existingQuestionMessage(UUID conversationId, QuestionView question) {
		if (question == null) {
			return null;
	}
		return messageRepository
				.findFirstByConversationIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersionAndRoleOrderBySequenceNumberDesc(
						conversationId,
						question.questionId(),
						question.questionnaireCode(),
						question.questionnaireVersion(),
						MessageRole.ASSISTANT)
				.map(this::messageView)
				.orElse(null);
}

	public <T> T readResponse(Reservation reservation, Class<T> responseType) {
		try {
			return objectMapper.readValue(reservation.responsePayload(), responseType);
	}
		catch (JacksonException exception) {
			throw new IllegalStateException("Stored interaction response is unreadable", exception);
	}
}

	public <T> T readUpstreamPayload(Reservation reservation, Class<T> payloadType) {
		try {
			return objectMapper.readValue(reservation.upstreamRequestPayload(), payloadType);
	}
		catch (JacksonException exception) {
			throw new IllegalStateException("Stored upstream request is unreadable", exception);
	}
}

	public String write(Object value) {
		try {
			return objectMapper.writeValueAsString(value);
	}
		catch (JacksonException exception) {
			throw new IllegalStateException("Interaction payload could not be serialized", exception);
	}
}

	private Reservation resumeReservation(
			Conversation conversation,
			ConversationInteraction interaction,
			boolean newlyCreated) {
		if (interaction.getStatus() == InteractionStatus.COMPLETED
				|| interaction.getStatus() == InteractionStatus.TERMINAL_FAILURE) {
			return reservation(conversation, interaction, newlyCreated);
	}
		if (conversation.getActiveInteractionId() != null
				&& !conversation.getActiveInteractionId().equals(interaction.getId())) {
			throw new ApiException(
					"CONCURRENT_MODIFICATION",
					"Another request is already being processed for this conversation.",
					HttpStatus.CONFLICT);
	}
		Instant now = Instant.now();
		conversation.beginInteraction(interaction.getId(), now);
		interaction.retry(now);
		return reservation(conversation, interaction, newlyCreated);
}

	private void validateExisting(
			ConversationInteraction interaction,
			UUID conversationId,
			InteractionOperation operation,
			String fingerprint) {
		if (!interaction.getConversationId().equals(conversationId)
				|| interaction.getOperationType() != operation
				|| !interaction.getRequestFingerprint().equals(fingerprint)) {
			throw new ApiException(
					"DUPLICATE_REQUEST_CONFLICT",
					"The client request ID was already used with different request contents.",
					HttpStatus.CONFLICT);
	}
}

	private void lockRequestId(String clientRequestId) {
		long key = advisoryKey(clientRequestId);
		jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
			try (PreparedStatement statement = connection.prepareStatement("select pg_advisory_xact_lock(?)")) {
				statement.setLong(1, key);
				statement.execute();
		}
			return null;
	});
}

	private long advisoryKey(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8));
			return ByteBuffer.wrap(digest).getLong();
	}
		catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
	}
}

	private ChatMessage appendMessage(
			Conversation conversation,
			UUID interactionId,
			MessageSpec spec,
			Instant now) {
		ChatMessage message = ChatMessage.create(
				conversation.getId(),
				messageRepository.findMaximumSequence(conversation.getId()) + 1,
				spec.role(),
				spec.type(),
				spec.text(),
				spec.language(),
				spec.questionId(),
				spec.questionnaireCode(),
				spec.questionnaireVersion(),
				interactionId,
				now);
		messageRepository.saveAndFlush(message);
		conversation.recordMessage(now);
		return message;
}

	private Conversation requireForUpdate(UUID conversationId) {
		return conversationRepository.findByIdForUpdate(conversationId).orElseThrow(this::notFound);
}

	private ConversationInteraction requireInteractionForUpdate(UUID interactionId) {
		return interactionRepository.findByIdForUpdate(interactionId)
				.orElseThrow(() -> new IllegalStateException("Conversation interaction was not found"));
}

	private void assertActive(Conversation conversation, UUID interactionId) {
		if (!interactionId.equals(conversation.getActiveInteractionId())) {
			throw new ApiException(
					"CONCURRENT_MODIFICATION",
					"The interaction no longer owns the conversation processing slot.",
					HttpStatus.CONFLICT);
	}
}

	private Reservation reservation(
			Conversation conversation,
			ConversationInteraction interaction,
			boolean newlyCreated) {
		return new Reservation(
				conversation.getId(),
				conversation.getAssessmentId(),
				conversation.getStatus(),
				conversation.getAssessmentStatus(),
				conversation.getAssessmentVersion(),
				conversation.getPreferredLanguage(),
				interaction.getId(),
				interaction.getStatus(),
				interaction.getUpstreamIdempotencyKey(),
				interaction.getUpstreamRequestPayload(),
				interaction.getResponsePayload(),
				interaction.getFailureCode(),
				newlyCreated);
}

	private ConversationSnapshot snapshot(Conversation conversation) {
		return new ConversationSnapshot(
				conversation.getId(),
				conversation.getAssessmentId(),
				conversation.getParticipantReference(),
				conversation.getStatus(),
				conversation.getPreferredLanguage(),
				conversation.getInteractionMode(),
				conversation.getAssessmentStatus(),
				conversation.getAssessmentVersion(),
				conversation.getDraftAgeMonths(),
				conversation.getDraftDistrict(),
				conversation.getDraftFirstConcernAgeMonths(),
				conversation.draftConcerns(),
				conversation.getActiveInteractionId(),
				conversation.getSubmissionReference(),
				conversation.getCreatedAt(),
				conversation.getUpdatedAt(),
				conversation.getLastMessageAt(),
				conversation.getCompletedAt());
}

	private MessageView messageView(ChatMessage message) {
		return new MessageView(
				message.getId(),
				message.getSequenceNumber(),
				message.getRole().name(),
				message.getMessageType().name(),
				message.getTextContent(),
				message.getLanguage(),
				message.getQuestionId(),
				message.getQuestionnaireCode(),
				message.getQuestionnaireVersion(),
				message.getCreatedAt());
}

	private ApiException notFound() {
		return new ApiException("CONVERSATION_NOT_FOUND", "The conversation was not found.", HttpStatus.NOT_FOUND);
}

	public record Reservation(
			UUID conversationId,
			UUID assessmentId,
			ConversationStatus conversationStatus,
			String assessmentStatus,
			Long assessmentVersion,
			String language,
			UUID interactionId,
			InteractionStatus interactionStatus,
			String upstreamIdempotencyKey,
			String upstreamRequestPayload,
			String responsePayload,
			String failureCode,
			boolean newlyCreated) {
}

	public record ConversationSnapshot(
			UUID conversationId,
			UUID assessmentId,
			UUID participantReference,
			ConversationStatus status,
			String language,
			InteractionMode interactionMode,
			String assessmentStatus,
			Long assessmentVersion,
			Integer draftAgeMonths,
			String draftDistrict,
			Integer draftFirstConcernAgeMonths,
			Set<String> draftPresentingConcerns,
			UUID activeInteractionId,
			UUID submissionReference,
			Instant createdAt,
			Instant updatedAt,
			Instant lastMessageAt,
			Instant completedAt) {

		public ConversationSnapshot(
				UUID conversationId,
				UUID assessmentId,
				UUID participantReference,
				ConversationStatus status,
				String language,
				String assessmentStatus,
				Long assessmentVersion,
				Integer draftAgeMonths,
				String draftDistrict,
				Integer draftFirstConcernAgeMonths,
				Set<String> draftPresentingConcerns,
				UUID activeInteractionId,
				UUID submissionReference,
				Instant createdAt,
				Instant updatedAt,
				Instant lastMessageAt,
				Instant completedAt) {
			this(conversationId, assessmentId, participantReference, status, language,
					InteractionMode.TEXT_AND_AUDIO, assessmentStatus, assessmentVersion,
					draftAgeMonths, draftDistrict, draftFirstConcernAgeMonths,
					draftPresentingConcerns, activeInteractionId, submissionReference,
					createdAt, updatedAt, lastMessageAt, completedAt);
		}
	}

	public record DraftResult(ConversationSnapshot conversation, boolean complete) {
}

	public record MessageSpec(
			MessageRole role,
			MessageType type,
			String text,
			String language,
			String questionId,
			String questionnaireCode,
			Integer questionnaireVersion) {
}

	public record CompletionPlan(
			String assessmentStatus,
			long assessmentVersion,
			boolean developmentOnly,
			NextAction nextAction,
			QuestionView question,
			MessageSpec userMessage,
			MessageSpec assistantMessage,
			boolean clearDraft,
			UUID submissionReference,
			CandidateAnswerView candidateAnswer) {

		public CompletionPlan(
				String assessmentStatus,
				long assessmentVersion,
				boolean developmentOnly,
				NextAction nextAction,
				QuestionView question,
				MessageSpec userMessage,
				MessageSpec assistantMessage,
				boolean clearDraft,
				UUID submissionReference) {
			this(assessmentStatus, assessmentVersion, developmentOnly, nextAction, question,
					userMessage, assistantMessage, clearDraft, submissionReference, null);
	}
}
	@Transactional
	public void delete(UUID conversationId) {
		jdbcTemplate.update("delete from candidate_answers where conversation_id = ?", conversationId);
		jdbcTemplate.update("delete from chat_messages where conversation_id = ?", conversationId);
		jdbcTemplate.update("delete from conversation_interactions where conversation_id = ?", conversationId);
		jdbcTemplate.update("delete from conversations where id = ?", conversationId);
	}
}
