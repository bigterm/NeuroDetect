package in.neurodetect.notification;

import static in.neurodetect.notification.dto.NotificationModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.notification.entity.NotificationPreferenceRecord;
import in.neurodetect.notification.entity.NotificationRecord;
import in.neurodetect.notification.exception.ApiException;
import in.neurodetect.notification.repository.InboxEventRepository;
import in.neurodetect.notification.repository.NotificationAuditRepository;
import in.neurodetect.notification.repository.NotificationDeliveryRepository;
import in.neurodetect.notification.repository.NotificationPreferenceRepository;
import in.neurodetect.notification.repository.NotificationRepository;
import in.neurodetect.notification.service.NotificationService;
import in.neurodetect.notification.service.NotificationSseHub;
import in.neurodetect.notification.service.NotificationTemplateCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationServiceUnitTests {

	@Mock private NotificationRepository notificationRepository;
	@Mock private NotificationDeliveryRepository deliveryRepository;
	@Mock private NotificationPreferenceRepository preferenceRepository;
	@Mock private InboxEventRepository inboxEventRepository;
	@Mock private NotificationAuditRepository auditRepository;
	@Mock private NotificationSseHub sseHub;

	private NotificationService service;

	@BeforeEach
	void setUp() {
		service = new NotificationService(
				notificationRepository,
				deliveryRepository,
				preferenceRepository,
				inboxEventRepository,
				auditRepository,
				new NotificationTemplateCatalog(),
				sseHub);
	}

	@Test
	void duplicateEventIsIgnoredIdempotently() {
		when(inboxEventRepository.existsByProducerServiceAndExternalEventId("case-management-service", "evt-dup"))
				.thenReturn(true);

		EventIngestionResponse res = service.ingestEvent(new NotificationEventEnvelope(
				"evt-dup", "case.doctor.assigned.v1", 1, Instant.now(),
				"case-management-service", "corr-1", List.of("doc-1"), "CASE", "c-1", "DOCTOR", Map.of()));

		assertEquals("DUPLICATE_IGNORED", res.status());
		assertEquals(0, res.notificationsCreated());
		verify(notificationRepository, never()).save(any());
	}

	@Test
	void createsNotificationAndPushesSseForAuthorizedRecipient() {
		when(inboxEventRepository.existsByProducerServiceAndExternalEventId("messaging-service", "evt-msg-1"))
				.thenReturn(false);
		when(notificationRepository.existsByRecipientUserIdAndSourceServiceAndSourceEventIdAndNotificationType(
				"parent-1", "messaging-service", "evt-msg-1", "NEW_MESSAGE")).thenReturn(false);
		when(preferenceRepository.findByUserIdAndNotificationTypeAndChannel("parent-1", "NEW_MESSAGE", "IN_APP"))
				.thenReturn(Optional.empty());
		when(notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull("parent-1"))
				.thenReturn(1L);

		EventIngestionResponse res = service.ingestEvent(new NotificationEventEnvelope(
				"evt-msg-1", "messaging.message.created.v1", 1, Instant.now(),
				"messaging-service", "corr-2", List.of("parent-1"), "THREAD", "t-1", "PARENT", Map.of()));

		assertEquals("PROCESSED", res.status());
		assertEquals(1, res.notificationsCreated());
		verify(notificationRepository, times(1)).save(any(NotificationRecord.class));
		verify(sseHub, times(1)).pushNotification(eq("parent-1"), any(), eq(1L));
	}

	@Test
	void mandatoryNotificationIgnoresDisabledPreference() {
		when(inboxEventRepository.existsByProducerServiceAndExternalEventId("case-management-service", "evt-rev-1"))
				.thenReturn(false);
		when(notificationRepository.existsByRecipientUserIdAndSourceServiceAndSourceEventIdAndNotificationType(
				"doc-1", "case-management-service", "evt-rev-1", "CASE_ASSIGNMENT_REVOKED")).thenReturn(false);
		when(notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull("doc-1"))
				.thenReturn(1L);

		EventIngestionResponse res = service.ingestEvent(new NotificationEventEnvelope(
				"evt-rev-1", "case.doctor.assignment.revoked.v1", 1, Instant.now(),
				"case-management-service", "corr-3", List.of("doc-1"), "CASE", "c-1", "DOCTOR", Map.of()));

		assertEquals(1, res.notificationsCreated());
	}

	@Test
	void cannotMarkAnotherUsersNotificationRead() {
		UUID notifId = UUID.randomUUID();
		when(notificationRepository.findByIdAndRecipientUserId(notifId, "other-user")).thenReturn(Optional.empty());

		ApiException ex = assertThrows(ApiException.class, () -> service.markRead("other-user", notifId));
		assertEquals("NOTIFICATION_NOT_FOUND", ex.getCode());
	}

	@Test
	void disabledOptionalPreferenceSuppressesNotification() {
		when(inboxEventRepository.existsByProducerServiceAndExternalEventId("messaging-service", "evt-msg-2"))
				.thenReturn(false);
		when(notificationRepository.existsByRecipientUserIdAndSourceServiceAndSourceEventIdAndNotificationType(
				"doc-2", "messaging-service", "evt-msg-2", "NEW_MESSAGE")).thenReturn(false);
		when(preferenceRepository.findByUserIdAndNotificationTypeAndChannel("doc-2", "NEW_MESSAGE", "IN_APP"))
				.thenReturn(Optional.of(new NotificationPreferenceRecord(
						UUID.randomUUID(), "doc-2", "NEW_MESSAGE", "IN_APP", false, Instant.now())));

		EventIngestionResponse res = service.ingestEvent(new NotificationEventEnvelope(
				"evt-msg-2", "messaging.message.created.v1", 1, Instant.now(),
				"messaging-service", "corr-4", List.of("doc-2"), "THREAD", "t-2", "DOCTOR", Map.of()));

		assertEquals(0, res.notificationsCreated());
		verify(notificationRepository, never()).save(any());
	}
}
