package in.neurodetect.messaging.service;

import static in.neurodetect.messaging.dto.MessagingModels.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.messaging.entity.MessageAuditRecord;
import in.neurodetect.messaging.entity.MessageRecord;
import in.neurodetect.messaging.entity.MessageThreadRecord;
import in.neurodetect.messaging.entity.OutboxEventRecord;
import in.neurodetect.messaging.entity.ThreadParticipantRecord;
import in.neurodetect.messaging.exception.ApiException;
import in.neurodetect.messaging.integration.CaseAuthorizationClient;
import in.neurodetect.messaging.integration.CaseAuthorizationClient.AuthorizedCaseContext;
import in.neurodetect.messaging.repository.MessageAuditRepository;
import in.neurodetect.messaging.repository.MessageRepository;
import in.neurodetect.messaging.repository.MessageThreadRepository;
import in.neurodetect.messaging.repository.OutboxEventRepository;
import in.neurodetect.messaging.repository.ThreadParticipantRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.ObjectMapper;

@Service
public class MessagingService {

	private static final Logger log = LoggerFactory.getLogger(MessagingService.class);
	private static final String DEFAULT_THREAD_TYPE = "DOCTOR_CAREGIVER";

	private final MessageThreadRepository threadRepository;
	private final ThreadParticipantRepository participantRepository;
	private final MessageRepository messageRepository;
	private final MessageAuditRepository auditRepository;
	private final OutboxEventRepository outboxRepository;
	private final CaseAuthorizationClient caseAuthClient;
	private final MessagingSseHub sseHub;
	private final ObjectMapper objectMapper;

	public MessagingService(
			MessageThreadRepository threadRepository,
			ThreadParticipantRepository participantRepository,
			MessageRepository messageRepository,
			MessageAuditRepository auditRepository,
			OutboxEventRepository outboxRepository,
			CaseAuthorizationClient caseAuthClient,
			MessagingSseHub sseHub,
			ObjectMapper objectMapper) {
		this.threadRepository = threadRepository;
		this.participantRepository = participantRepository;
		this.messageRepository = messageRepository;
		this.auditRepository = auditRepository;
		this.outboxRepository = outboxRepository;
		this.caseAuthClient = caseAuthClient;
		this.sseHub = sseHub;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public ThreadSummaryResponse createOrFindThread(Jwt jwt, CreateOrFindThreadRequest request, String correlationId) {
		String userId = jwt.getSubject();
		String role = resolveRole(jwt);
		String displayName = resolveDisplayName(jwt, role);
		String threadType = (request.threadType() == null || request.threadType().isBlank())
				? DEFAULT_THREAD_TYPE
				: request.threadType().trim().toUpperCase();

		AuthorizedCaseContext caseCtx = caseAuthClient.verifyCaseAccess(
				request.caseId(), userId, role, jwt.getTokenValue());

		Optional<MessageThreadRecord> existing = threadRepository
				.findFirstByCaseIdAndThreadTypeAndStatusOrderByCreatedAtDesc(caseCtx.caseId(), threadType, "ACTIVE");

		Instant now = Instant.now();
		MessageThreadRecord thread;
		if (existing.isPresent()) {
			thread = existing.get();
			ensureParticipant(thread.getId(), userId, role, displayName, now);
		} else {
			thread = new MessageThreadRecord(
					UUID.randomUUID(),
					caseCtx.caseId(),
					caseCtx.childId(),
					caseCtx.caseReference(),
					threadType,
					userId,
					now);
			threadRepository.save(thread);
			ensureParticipant(thread.getId(), userId, role, displayName, now);

			// Add the counterpart participant if known
			if ("DOCTOR".equals(role) && caseCtx.caregiverUserId() != null && !caseCtx.caregiverUserId().isBlank()) {
				ensureParticipant(thread.getId(), caseCtx.caregiverUserId(), "CAREGIVER", "Caregiver", now);
			} else if (request.recipientUserId() != null && !request.recipientUserId().isBlank()
					&& !request.recipientUserId().equals(userId)) {
				String otherRole = "DOCTOR".equals(role) ? "CAREGIVER" : "DOCTOR";
				String otherName = (request.recipientDisplayName() != null && !request.recipientDisplayName().isBlank())
						? request.recipientDisplayName()
						: (caseCtx.assignedDoctorName() != null ? caseCtx.assignedDoctorName() : otherRole);
				ensureParticipant(thread.getId(), request.recipientUserId().trim(), otherRole, otherName, now);
			}

			auditRepository.save(new MessageAuditRecord(
					UUID.randomUUID(), thread.getId(), null, "THREAD_CREATED", userId, now, correlationId,
					"caseId=" + caseCtx.caseId()));
		}

		return toThreadSummary(thread, userId);
	}

	@Transactional(readOnly = true)
	public PagedThreadsResponse listThreads(Jwt jwt, int page, int size) {
		String userId = jwt.getSubject();
		int safePage = Math.max(0, page);
		int safeSize = Math.min(Math.max(1, size), 50);
		Page<MessageThreadRecord> threads = threadRepository.findAuthorizedThreadsForUser(
				userId, PageRequest.of(safePage, safeSize));
		List<ThreadSummaryResponse> content = threads.getContent().stream()
				.map(t -> toThreadSummary(t, userId))
				.toList();
		long totalUnread = computeTotalUnread(userId);
		return new PagedThreadsResponse(
				content, threads.getNumber(), threads.getSize(),
				threads.getTotalElements(), threads.getTotalPages(), totalUnread);
	}

	@Transactional(readOnly = true)
	public ThreadSummaryResponse getThread(Jwt jwt, UUID threadId) {
		String userId = jwt.getSubject();
		MessageThreadRecord thread = requireAuthorizedThread(threadId, userId);
		return toThreadSummary(thread, userId);
	}

	@Transactional(readOnly = true)
	public PagedMessagesResponse listMessages(Jwt jwt, UUID threadId, int page, int size) {
		String userId = jwt.getSubject();
		requireAuthorizedThread(threadId, userId);
		int safePage = Math.max(0, page);
		int safeSize = Math.min(Math.max(1, size), 100);
		Page<MessageRecord> messages = messageRepository.findByThreadIdOrderByCreatedAtAsc(
				threadId, PageRequest.of(safePage, safeSize));
		return new PagedMessagesResponse(
				messages.getContent().stream().map(this::toMessageResponse).toList(),
				messages.getNumber(),
				messages.getSize(),
				messages.getTotalElements(),
				messages.getTotalPages());
	}

	@Transactional
	public MessageResponse sendMessage(Jwt jwt, UUID threadId, SendMessageRequest request, String correlationId) {
		String userId = jwt.getSubject();
		String role = resolveRole(jwt);
		MessageThreadRecord thread = requireAuthorizedThread(threadId, userId);

		if (!thread.isWritable()) {
			throw new ApiException(
					"THREAD_READ_ONLY",
					"This conversation is closed and cannot receive new messages.",
					HttpStatus.CONFLICT);
		}

		// Re-verify active case assignment before writing
		caseAuthClient.verifyCaseAccess(thread.getCaseId(), userId, role, jwt.getTokenValue());

		String trimmedBody = request.body() == null ? "" : request.body().trim();
		if (trimmedBody.isEmpty() || trimmedBody.length() > 2000) {
			throw new ApiException(
					"MESSAGE_VALIDATION_FAILED",
					"Message body must be between 1 and 2000 characters.",
					HttpStatus.BAD_REQUEST);
		}

		String clientMsgId = (request.clientMessageId() == null || request.clientMessageId().isBlank())
				? UUID.randomUUID().toString()
				: request.clientMessageId().trim();

		// Idempotency check
		Optional<MessageRecord> duplicate = messageRepository
				.findByThreadIdAndSenderUserIdAndClientMessageId(threadId, userId, clientMsgId);
		if (duplicate.isPresent()) {
			return toMessageResponse(duplicate.get());
		}

		Instant now = Instant.now();
		MessageRecord saved = new MessageRecord(
				UUID.randomUUID(),
				threadId,
				userId,
				"PARENT".equals(role) ? "CAREGIVER" : role,
				"TEXT",
				trimmedBody,
				clientMsgId,
				request.replyToMessageId(),
				now);
		messageRepository.save(saved);

		thread.recordLastMessage(now, trimmedBody);
		threadRepository.save(thread);

		// Sender has read up to their own sent message
		participantRepository.findByThreadIdAndUserId(threadId, userId).ifPresent(p -> {
			p.markRead(saved.getId(), now);
			participantRepository.save(p);
		});

		// Audit without logging raw message body
		auditRepository.save(new MessageAuditRecord(
				UUID.randomUUID(), threadId, saved.getId(), "MESSAGE_SENT", userId, now, correlationId,
				"role=" + role + ",length=" + trimmedBody.length()));

		// Transactional outbox event for notification-service (excluding sender, no message body)
		List<ThreadParticipantRecord> recipients = participantRepository.findByThreadId(threadId).stream()
				.filter(p -> p.isActive() && !p.getUserId().equals(userId))
				.toList();
		if (!recipients.isEmpty()) {
			List<String> recipientIds = recipients.stream().map(ThreadParticipantRecord::getUserId).toList();
			String recipientRoleHint = recipients.get(0).getParticipantRole();
			String payloadJson = buildNotificationEventJson(
					saved.getId(), threadId, thread.getCaseId(), userId, recipientIds, recipientRoleHint, correlationId, now);
			outboxRepository.save(new OutboxEventRecord(
					UUID.randomUUID(),
					"messaging.message.created.v1",
					saved.getId().toString(),
					payloadJson,
					now));
		}

		MessageResponse response = toMessageResponse(saved);
		for (ThreadParticipantRecord recipient : recipients) {
			sseHub.pushMessage(recipient.getUserId(), response);
		}

		log.info("Message {} persisted in thread {} by role {}", saved.getId(), threadId, role);
		return response;
	}

	@Transactional
	public UnreadCountResponse markRead(Jwt jwt, UUID threadId, MarkReadRequest request, String correlationId) {
		String userId = jwt.getSubject();
		requireAuthorizedThread(threadId, userId);

		ThreadParticipantRecord participant = participantRepository.findByThreadIdAndUserId(threadId, userId)
				.filter(ThreadParticipantRecord::isActive)
				.orElseThrow(() -> new ApiException(
						"PARTICIPANT_NOT_AUTHORIZED",
						"You are not an active participant in this conversation.",
						HttpStatus.FORBIDDEN));

		UUID targetMessageId = request != null && request.lastReadMessageId() != null
				? request.lastReadMessageId()
				: messageRepository.findFirstByThreadIdOrderByCreatedAtDesc(threadId)
						.map(MessageRecord::getId)
						.orElse(null);

		Instant now = Instant.now();
		participant.markRead(targetMessageId, now);
		participantRepository.save(participant);

		auditRepository.save(new MessageAuditRecord(
				UUID.randomUUID(), threadId, targetMessageId, "MESSAGE_READ", userId, now, correlationId, null));

		return new UnreadCountResponse(computeTotalUnread(userId));
	}

	@Transactional(readOnly = true)
	public UnreadCountResponse unreadCount(Jwt jwt) {
		return new UnreadCountResponse(computeTotalUnread(jwt.getSubject()));
	}

	@Transactional
	public ThreadSummaryResponse closeThread(Jwt jwt, UUID threadId, CloseThreadRequest request, String correlationId) {
		String userId = jwt.getSubject();
		String role = resolveRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new ApiException(
					"PARTICIPANT_NOT_AUTHORIZED",
					"Only the assigned doctor may close a clinical thread.",
					HttpStatus.FORBIDDEN);
		}
		MessageThreadRecord thread = requireAuthorizedThread(threadId, userId);
		Instant now = Instant.now();
		String reason = request != null && request.reason() != null ? request.reason().trim() : "Closed by clinician";
		thread.close(reason, now);
		threadRepository.save(thread);
		auditRepository.save(new MessageAuditRecord(
				UUID.randomUUID(), threadId, null, "THREAD_CLOSED", userId, now, correlationId, reason));
		return toThreadSummary(thread, userId);
	}

	@Transactional
	public ThreadSummaryResponse reopenThread(Jwt jwt, UUID threadId, String correlationId) {
		String userId = jwt.getSubject();
		String role = resolveRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new ApiException(
					"PARTICIPANT_NOT_AUTHORIZED",
					"Only the assigned doctor may reopen a clinical thread.",
					HttpStatus.FORBIDDEN);
		}
		MessageThreadRecord thread = requireAuthorizedThread(threadId, userId);
		caseAuthClient.verifyCaseAccess(thread.getCaseId(), userId, role, jwt.getTokenValue());
		Instant now = Instant.now();
		thread.reopen(now);
		threadRepository.save(thread);
		auditRepository.save(new MessageAuditRecord(
				UUID.randomUUID(), threadId, null, "THREAD_REOPENED", userId, now, correlationId, null));
		return toThreadSummary(thread, userId);
	}

	public SseEmitter openStream(Jwt jwt) {
		return sseHub.register(jwt.getSubject());
	}

	private MessageThreadRecord requireAuthorizedThread(UUID threadId, String userId) {
		MessageThreadRecord thread = threadRepository.findById(threadId)
				.orElseThrow(() -> new ApiException("THREAD_NOT_FOUND", "Conversation thread not found.", HttpStatus.NOT_FOUND));
		ThreadParticipantRecord participant = participantRepository.findByThreadIdAndUserId(threadId, userId)
				.orElseThrow(() -> new ApiException(
						"PARTICIPANT_NOT_AUTHORIZED",
						"You are not authorized to access this conversation.",
						HttpStatus.FORBIDDEN));
		if (!participant.isActive()) {
			throw new ApiException(
					"PARTICIPANT_NOT_AUTHORIZED",
					"Your access to this conversation has been revoked.",
					HttpStatus.FORBIDDEN);
		}
		return thread;
	}

	private void ensureParticipant(UUID threadId, String userId, String role, String displayName, Instant now) {
		String normalizedRole = "PARENT".equalsIgnoreCase(role) ? "CAREGIVER" : role.toUpperCase();
		if (participantRepository.findByThreadIdAndUserId(threadId, userId).isEmpty()) {
			participantRepository.save(new ThreadParticipantRecord(
					UUID.randomUUID(), threadId, userId, normalizedRole, displayName, now));
		}
	}

	private long computeThreadUnread(UUID threadId, String userId) {
		Optional<ThreadParticipantRecord> participant = participantRepository.findByThreadIdAndUserId(threadId, userId);
		if (participant.isEmpty() || !participant.get().isActive()) {
			return 0;
		}
		Instant lastReadAt = participant.get().getLastReadAt();
		if (lastReadAt == null) {
			return messageRepository.countByThreadIdAndSenderUserIdNot(threadId, userId);
		}
		return messageRepository.countByThreadIdAndSenderUserIdNotAndCreatedAtAfter(threadId, userId, lastReadAt);
	}

	private long computeTotalUnread(String userId) {
		return participantRepository.findByUserIdAndAccessRevokedAtIsNull(userId).stream()
				.mapToLong(p -> computeThreadUnread(p.getThreadId(), userId))
				.sum();
	}

	private ThreadSummaryResponse toThreadSummary(MessageThreadRecord thread, String currentUserId) {
		List<ParticipantView> participants = participantRepository.findByThreadId(thread.getId()).stream()
				.map(p -> new ParticipantView(
						p.getUserId(), p.getParticipantRole(), p.getDisplayName(), p.isActive(), p.getLastReadAt()))
				.toList();
		long unread = computeThreadUnread(thread.getId(), currentUserId);
		return new ThreadSummaryResponse(
				thread.getId(),
				thread.getCaseId(),
				thread.getChildId(),
				thread.getCaseReference(),
				thread.getThreadType(),
				thread.getStatus(),
				thread.getCreatedAt(),
				thread.getLastMessageAt(),
				thread.getLastMessagePreview(),
				unread,
				participants);
	}

	private MessageResponse toMessageResponse(MessageRecord m) {
		return new MessageResponse(
				m.getId(), m.getThreadId(), m.getSenderUserId(), m.getSenderRole(),
				m.getMessageType(), m.getBody(), m.getClientMessageId(),
				m.getStatus(), m.getReplyToMessageId(), m.getCreatedAt());
	}

	private String buildNotificationEventJson(
			UUID messageId,
			UUID threadId,
			UUID caseId,
			String senderUserId,
			List<String> recipientIds,
			String recipientRoleHint,
			String correlationId,
			Instant now) {
		Map<String, Object> envelope = new LinkedHashMap<>();
		envelope.put("eventId", "msg-" + messageId);
		envelope.put("eventType", "messaging.message.created.v1");
		envelope.put("eventVersion", 1);
		envelope.put("occurredAt", now.toString());
		envelope.put("producerService", "messaging-service");
		envelope.put("correlationId", correlationId != null ? correlationId : UUID.randomUUID().toString());
		envelope.put("recipientUserIds", recipientIds);
		envelope.put("relatedResourceType", "THREAD");
		envelope.put("relatedResourceId", threadId.toString());
		envelope.put("recipientRoleHint", "CAREGIVER".equals(recipientRoleHint) ? "PARENT" : recipientRoleHint);
		envelope.put("payload", Map.of(
				"messageId", messageId.toString(),
				"threadId", threadId.toString(),
				"caseId", caseId.toString(),
				"senderUserId", senderUserId));
		return objectMapper.writeValueAsString(envelope);
	}

	private String resolveRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (realmAccess instanceof Map<?, ?> realm && realm.get("roles") instanceof List<?> roles) {
			List<String> normalized = roles.stream()
					.filter(String.class::isInstance)
					.map(String.class::cast)
					.map(String::toUpperCase)
					.toList();
			if (normalized.contains("DOCTOR")) return "DOCTOR";
			if (normalized.contains("PARENT")) return "PARENT";
		}
		throw new ApiException(
				"PARTICIPANT_NOT_AUTHORIZED",
				"Only assigned doctors and authorized caregivers may access clinical messaging.",
				HttpStatus.FORBIDDEN);
	}

	private String resolveDisplayName(Jwt jwt, String fallbackRole) {
		String name = jwt.getClaimAsString("name");
		if (name != null && !name.isBlank()) return name;
		String preferred = jwt.getClaimAsString("preferred_username");
		if (preferred != null && !preferred.isBlank()) return preferred;
		return "DOCTOR".equals(fallbackRole) ? "Clinician" : "Caregiver";
	}
}
