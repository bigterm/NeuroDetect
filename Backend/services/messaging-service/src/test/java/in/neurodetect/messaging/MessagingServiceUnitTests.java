package in.neurodetect.messaging;

import static in.neurodetect.messaging.dto.MessagingModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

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
import in.neurodetect.messaging.service.MessagingService;
import in.neurodetect.messaging.service.MessagingSseHub;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class MessagingServiceUnitTests {

	@Mock private MessageThreadRepository threadRepository;
	@Mock private ThreadParticipantRepository participantRepository;
	@Mock private MessageRepository messageRepository;
	@Mock private MessageAuditRepository auditRepository;
	@Mock private OutboxEventRepository outboxRepository;
	@Mock private CaseAuthorizationClient caseAuthClient;
	@Mock private MessagingSseHub sseHub;

	private MessagingService service;

	@BeforeEach
	void setUp() {
		service = new MessagingService(
				threadRepository, participantRepository, messageRepository,
				auditRepository, outboxRepository, caseAuthClient, sseHub, new ObjectMapper());
	}

	private Jwt jwtFor(String sub, String role) {
		return Jwt.withTokenValue("tok-" + sub)
				.header("alg", "none")
				.subject(sub)
				.claim("realm_access", Map.of("roles", List.of(role)))
				.claim("name", role + " User")
				.build();
	}

	@Test
	void doctorSendsMessagePersistsOutboxWithoutBody() {
		UUID threadId = UUID.randomUUID();
		UUID caseId = UUID.randomUUID();
		Instant now = Instant.now();
		MessageThreadRecord thread = new MessageThreadRecord(threadId, caseId, UUID.randomUUID(), "CASE-001", "DOCTOR_CAREGIVER", "doc-1", now);
		ThreadParticipantRecord doc = new ThreadParticipantRecord(UUID.randomUUID(), threadId, "doc-1", "DOCTOR", "Dr. Rao", now);
		ThreadParticipantRecord parent = new ThreadParticipantRecord(UUID.randomUUID(), threadId, "parent-1", "CAREGIVER", "Caregiver", now);

		when(threadRepository.findById(threadId)).thenReturn(Optional.of(thread));
		when(participantRepository.findByThreadIdAndUserId(threadId, "doc-1")).thenReturn(Optional.of(doc));
		when(participantRepository.findByThreadId(threadId)).thenReturn(List.of(doc, parent));
		when(messageRepository.findByThreadIdAndSenderUserIdAndClientMessageId(threadId, "doc-1", "cmid-1"))
				.thenReturn(Optional.empty());
		when(caseAuthClient.verifyCaseAccess(eq(caseId), eq("doc-1"), eq("DOCTOR"), any()))
				.thenReturn(new AuthorizedCaseContext(caseId, "CASE-001", UUID.randomUUID(), "parent-1", "Dr. Rao", "ASSIGNED"));

		MessageResponse res = service.sendMessage(
				jwtFor("doc-1", "DOCTOR"), threadId,
				new SendMessageRequest("Please share how sleep has been this week.", "cmid-1", null), "corr-1");

		assertEquals("Please share how sleep has been this week.", res.body());
		ArgumentCaptor<OutboxEventRecord> outboxCaptor = ArgumentCaptor.forClass(OutboxEventRecord.class);
		verify(outboxRepository).save(outboxCaptor.capture());
		String outboxJson = outboxCaptor.getValue().getPayloadJson();
		assertTrue(outboxJson.contains("messaging.message.created.v1"));
		assertTrue(outboxJson.contains("parent-1"));
		assertFalse(outboxJson.contains("sleep has been"), "Outbox notification event must not leak clinical message body");
		verify(sseHub).pushMessage(eq("parent-1"), any());
	}

	@Test
	void duplicateClientMessageIdReturnsExistingMessageIdempotently() {
		UUID threadId = UUID.randomUUID();
		UUID caseId = UUID.randomUUID();
		Instant now = Instant.now();
		MessageThreadRecord thread = new MessageThreadRecord(threadId, caseId, null, "CASE-002", "DOCTOR_CAREGIVER", "doc-1", now);
		ThreadParticipantRecord doc = new ThreadParticipantRecord(UUID.randomUUID(), threadId, "doc-1", "DOCTOR", "Dr. Rao", now);
		MessageRecord existing = new MessageRecord(UUID.randomUUID(), threadId, "doc-1", "DOCTOR", "TEXT", "Hello", "dup-key", null, now);

		when(threadRepository.findById(threadId)).thenReturn(Optional.of(thread));
		when(participantRepository.findByThreadIdAndUserId(threadId, "doc-1")).thenReturn(Optional.of(doc));
		when(caseAuthClient.verifyCaseAccess(eq(caseId), eq("doc-1"), eq("DOCTOR"), any()))
				.thenReturn(new AuthorizedCaseContext(caseId, "CASE-002", null, "parent-1", "Dr. Rao", "ASSIGNED"));
		when(messageRepository.findByThreadIdAndSenderUserIdAndClientMessageId(threadId, "doc-1", "dup-key"))
				.thenReturn(Optional.of(existing));

		MessageResponse res = service.sendMessage(
				jwtFor("doc-1", "DOCTOR"), threadId, new SendMessageRequest("Hello", "dup-key", null), "corr-2");

		assertEquals(existing.getId(), res.id());
		verify(messageRepository, never()).save(any());
		verify(outboxRepository, never()).save(any());
	}

	@Test
	void closedThreadRejectsNewMessages() {
		UUID threadId = UUID.randomUUID();
		Instant now = Instant.now();
		MessageThreadRecord thread = new MessageThreadRecord(threadId, UUID.randomUUID(), null, "CASE-003", "DOCTOR_CAREGIVER", "doc-1", now);
		thread.close("Completed", now);
		ThreadParticipantRecord doc = new ThreadParticipantRecord(UUID.randomUUID(), threadId, "doc-1", "DOCTOR", "Dr. Rao", now);

		when(threadRepository.findById(threadId)).thenReturn(Optional.of(thread));
		when(participantRepository.findByThreadIdAndUserId(threadId, "doc-1")).thenReturn(Optional.of(doc));

		ApiException ex = assertThrows(ApiException.class, () ->
				service.sendMessage(jwtFor("doc-1", "DOCTOR"), threadId, new SendMessageRequest("Hi", "k1", null), "c"));
		assertEquals("THREAD_READ_ONLY", ex.getCode());
	}

	@Test
	void revokedParticipantIsRejected() {
		UUID threadId = UUID.randomUUID();
		Instant now = Instant.now();
		MessageThreadRecord thread = new MessageThreadRecord(threadId, UUID.randomUUID(), null, "CASE-004", "DOCTOR_CAREGIVER", "doc-1", now);
		ThreadParticipantRecord revoked = new ThreadParticipantRecord(UUID.randomUUID(), threadId, "doc-old", "DOCTOR", "Dr. Old", now);
		revoked.revokeAccess(now);

		when(threadRepository.findById(threadId)).thenReturn(Optional.of(thread));
		when(participantRepository.findByThreadIdAndUserId(threadId, "doc-old")).thenReturn(Optional.of(revoked));

		ApiException ex = assertThrows(ApiException.class, () ->
				service.listMessages(jwtFor("doc-old", "DOCTOR"), threadId, 0, 20));
		assertEquals("PARTICIPANT_NOT_AUTHORIZED", ex.getCode());
	}
}
