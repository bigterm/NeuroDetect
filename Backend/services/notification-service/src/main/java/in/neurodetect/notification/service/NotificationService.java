package in.neurodetect.notification.service;

import static in.neurodetect.notification.dto.NotificationModels.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.notification.entity.InboxEventRecord;
import in.neurodetect.notification.entity.NotificationAuditRecord;
import in.neurodetect.notification.entity.NotificationDeliveryRecord;
import in.neurodetect.notification.entity.NotificationPreferenceRecord;
import in.neurodetect.notification.entity.NotificationRecord;
import in.neurodetect.notification.exception.ApiException;
import in.neurodetect.notification.repository.InboxEventRepository;
import in.neurodetect.notification.repository.NotificationAuditRepository;
import in.neurodetect.notification.repository.NotificationDeliveryRepository;
import in.neurodetect.notification.repository.NotificationPreferenceRepository;
import in.neurodetect.notification.repository.NotificationRepository;
import in.neurodetect.notification.service.NotificationTemplateCatalog.ResolvedTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class NotificationService {

	private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

	private final NotificationRepository notificationRepository;
	private final NotificationDeliveryRepository deliveryRepository;
	private final NotificationPreferenceRepository preferenceRepository;
	private final InboxEventRepository inboxEventRepository;
	private final NotificationAuditRepository auditRepository;
	private final NotificationTemplateCatalog templateCatalog;
	private final NotificationSseHub sseHub;

	public NotificationService(
			NotificationRepository notificationRepository,
			NotificationDeliveryRepository deliveryRepository,
			NotificationPreferenceRepository preferenceRepository,
			InboxEventRepository inboxEventRepository,
			NotificationAuditRepository auditRepository,
			NotificationTemplateCatalog templateCatalog,
			NotificationSseHub sseHub) {
		this.notificationRepository = notificationRepository;
		this.deliveryRepository = deliveryRepository;
		this.preferenceRepository = preferenceRepository;
		this.inboxEventRepository = inboxEventRepository;
		this.auditRepository = auditRepository;
		this.templateCatalog = templateCatalog;
		this.sseHub = sseHub;
	}

	@Transactional
	public EventIngestionResponse ingestEvent(NotificationEventEnvelope envelope) {
		if (inboxEventRepository.existsByProducerServiceAndExternalEventId(
				envelope.producerService(), envelope.eventId())) {
			return new EventIngestionResponse(envelope.eventId(), "DUPLICATE_IGNORED", 0);
		}

		Instant now = Instant.now();
		InboxEventRecord inbox = new InboxEventRecord(
				UUID.randomUUID(),
				envelope.eventId(),
				envelope.producerService(),
				envelope.eventType(),
				envelope.eventVersion(),
				now);
		inboxEventRepository.save(inbox);

		ResolvedTemplate template = templateCatalog.resolve(
				envelope.eventType(),
				envelope.relatedResourceId(),
				envelope.recipientRoleHint(),
				envelope.payload());

		if (template == null) {
			inbox.markFailed("UNSUPPORTED_EVENT_TYPE", now);
			inboxEventRepository.save(inbox);
			throw new ApiException(
					"UNSUPPORTED_EVENT_TYPE",
					"Event type is not supported: " + envelope.eventType(),
					HttpStatus.BAD_REQUEST);
		}

		int created = 0;
		List<NotificationRecord> createdRecords = new ArrayList<>();
		for (String rawRecipient : envelope.recipientUserIds().stream().distinct().toList()) {
			String recipientId = rawRecipient.trim();
			if (recipientId.isEmpty()) {
				continue;
			}
			if (notificationRepository.existsByRecipientUserIdAndSourceServiceAndSourceEventIdAndNotificationType(
					recipientId, envelope.producerService(), envelope.eventId(), template.notificationType())) {
				continue;
			}
			if (!isChannelEnabled(recipientId, template.notificationType(), "IN_APP", template.mandatory())) {
				continue;
			}

			NotificationRecord record = new NotificationRecord(
					UUID.randomUUID(),
					recipientId,
					template.notificationType(),
					template.title(),
					template.body(),
					envelope.producerService(),
					envelope.eventId(),
					envelope.relatedResourceType(),
					envelope.relatedResourceId(),
					template.actionPath(),
					template.priority(),
					now);
			notificationRepository.save(record);
			deliveryRepository.save(new NotificationDeliveryRecord(
					UUID.randomUUID(), record.getId(), "IN_APP", "DELIVERED", now));
			auditRepository.save(new NotificationAuditRecord(
					UUID.randomUUID(), record.getId(), "CREATED", envelope.producerService(), now,
					"type=" + template.notificationType()));
			createdRecords.add(record);
			created++;
		}

		inbox.markProcessed(now);
		inboxEventRepository.save(inbox);

		for (NotificationRecord record : createdRecords) {
			long unread = notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(
					record.getRecipientUserId());
			sseHub.pushNotification(record.getRecipientUserId(), toItem(record), unread);
		}

		log.info("Processed notification event {} ({}) from {} -> {} notifications",
				envelope.eventId(), envelope.eventType(), envelope.producerService(), created);
		return new EventIngestionResponse(envelope.eventId(), "PROCESSED", created);
	}

	@Transactional(readOnly = true)
	public PagedNotificationsResponse listForUser(String userId, String status, int page, int size) {
		int safePage = Math.max(0, page);
		int safeSize = Math.min(Math.max(1, size), 50);
		PageRequest pageable = PageRequest.of(safePage, safeSize);
		String filter = status == null ? "all" : status.toLowerCase(Locale.ROOT);

		Page<NotificationRecord> result = switch (filter) {
			case "unread" -> notificationRepository
					.findByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNullOrderByCreatedAtDesc(userId, pageable);
			case "read" -> notificationRepository
					.findByRecipientUserIdAndReadAtIsNotNullAndArchivedAtIsNullOrderByCreatedAtDesc(userId, pageable);
			case "archived" -> notificationRepository
					.findByRecipientUserIdAndArchivedAtIsNotNullOrderByCreatedAtDesc(userId, pageable);
			default -> notificationRepository
					.findByRecipientUserIdAndArchivedAtIsNullOrderByCreatedAtDesc(userId, pageable);
		};

		long unreadCount = notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(userId);
		return new PagedNotificationsResponse(
				result.getContent().stream().map(this::toItem).toList(),
				result.getNumber(),
				result.getSize(),
				result.getTotalElements(),
				result.getTotalPages(),
				unreadCount);
	}

	@Transactional(readOnly = true)
	public UnreadCountResponse unreadCount(String userId) {
		return new UnreadCountResponse(
				notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(userId));
	}

	@Transactional
	public NotificationItemResponse markRead(String userId, UUID notificationId) {
		NotificationRecord record = notificationRepository.findByIdAndRecipientUserId(notificationId, userId)
				.orElseThrow(() -> new ApiException(
						"NOTIFICATION_NOT_FOUND",
						"Notification not found.",
						HttpStatus.NOT_FOUND));
		Instant now = Instant.now();
		record.markRead(now);
		notificationRepository.save(record);
		auditRepository.save(new NotificationAuditRecord(
				UUID.randomUUID(), record.getId(), "READ", userId, now, null));
		long unread = notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(userId);
		sseHub.pushUnreadCount(userId, unread);
		return toItem(record);
	}

	@Transactional
	public UnreadCountResponse markAllRead(String userId) {
		Instant now = Instant.now();
		int updated = notificationRepository.markAllReadForUser(userId, now);
		if (updated > 0) {
			auditRepository.save(new NotificationAuditRecord(
					UUID.randomUUID(), null, "READ_ALL", userId, now, "count=" + updated));
		}
		sseHub.pushUnreadCount(userId, 0);
		return new UnreadCountResponse(0);
	}

	@Transactional
	public NotificationItemResponse archive(String userId, UUID notificationId) {
		NotificationRecord record = notificationRepository.findByIdAndRecipientUserId(notificationId, userId)
				.orElseThrow(() -> new ApiException(
						"NOTIFICATION_NOT_FOUND",
						"Notification not found.",
						HttpStatus.NOT_FOUND));
		Instant now = Instant.now();
		record.archive(now);
		notificationRepository.save(record);
		auditRepository.save(new NotificationAuditRecord(
				UUID.randomUUID(), record.getId(), "ARCHIVED", userId, now, null));
		long unread = notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(userId);
		sseHub.pushUnreadCount(userId, unread);
		return toItem(record);
	}

	@Transactional(readOnly = true)
	public List<PreferenceItemDto> getPreferences(String userId) {
		Map<String, Boolean> stored = new LinkedHashMap<>();
		for (NotificationPreferenceRecord pref : preferenceRepository.findByUserId(userId)) {
			if ("IN_APP".equalsIgnoreCase(pref.getChannel())) {
				stored.put(pref.getNotificationType(), pref.isEnabled());
			}
		}
		List<PreferenceItemDto> items = new ArrayList<>();
		for (String type : NotificationTemplateCatalog.CONFIGURABLE_TYPES) {
			boolean mandatory = templateCatalog.isMandatory(type);
			boolean enabled = mandatory || stored.getOrDefault(type, true);
			items.add(new PreferenceItemDto(type, "IN_APP", enabled, mandatory));
		}
		return items;
	}

	@Transactional
	public List<PreferenceItemDto> updatePreferences(String userId, UpdatePreferencesRequest request) {
		Instant now = Instant.now();
		for (PreferenceItemDto item : request.preferences()) {
			String type = item.notificationType().trim().toUpperCase(Locale.ROOT);
			String channel = item.channel().trim().toUpperCase(Locale.ROOT);
			if (!NotificationTemplateCatalog.CONFIGURABLE_TYPES.contains(type) || !"IN_APP".equals(channel)) {
				continue;
			}
			boolean effectiveEnabled = templateCatalog.isMandatory(type) || item.enabled();
			Optional<NotificationPreferenceRecord> existing = preferenceRepository
					.findByUserIdAndNotificationTypeAndChannel(userId, type, channel);
			if (existing.isPresent()) {
				existing.get().updateEnabled(effectiveEnabled, now);
				preferenceRepository.save(existing.get());
			} else {
				preferenceRepository.save(new NotificationPreferenceRecord(
						UUID.randomUUID(), userId, type, channel, effectiveEnabled, now));
			}
		}
		return getPreferences(userId);
	}

	public SseEmitter openStream(String userId) {
		long unread = notificationRepository.countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(userId);
		return sseHub.register(userId, unread);
	}

	private boolean isChannelEnabled(String userId, String notificationType, String channel, boolean mandatory) {
		if (mandatory) {
			return true;
		}
		return preferenceRepository.findByUserIdAndNotificationTypeAndChannel(userId, notificationType, channel)
				.map(NotificationPreferenceRecord::isEnabled)
				.orElse(true);
	}

	private NotificationItemResponse toItem(NotificationRecord r) {
		return new NotificationItemResponse(
				r.getId(),
				r.getNotificationType(),
				r.getTitle(),
				r.getBody(),
				r.getPriority(),
				r.getRelatedResourceType(),
				r.getRelatedResourceId(),
				r.getActionPath(),
				r.getReadAt() != null,
				r.getReadAt(),
				r.getArchivedAt() != null,
				r.getCreatedAt());
	}
}
