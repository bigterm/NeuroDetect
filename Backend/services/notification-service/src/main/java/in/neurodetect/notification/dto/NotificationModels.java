package in.neurodetect.notification.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public final class NotificationModels {

	private NotificationModels() {}

	public record NotificationEventEnvelope(
			@NotBlank String eventId,
			@NotBlank String eventType,
			int eventVersion,
			@NotNull Instant occurredAt,
			@NotBlank String producerService,
			String correlationId,
			@NotEmpty List<@NotBlank String> recipientUserIds,
			String relatedResourceType,
			String relatedResourceId,
			String recipientRoleHint,
			Map<String, Object> payload
	) {}

	public record EventIngestionResponse(
			String eventId,
			String status,
			int notificationsCreated
	) {}

	public record NotificationItemResponse(
			UUID id,
			String notificationType,
			String title,
			String body,
			String priority,
			String relatedResourceType,
			String relatedResourceId,
			String actionPath,
			boolean read,
			Instant readAt,
			boolean archived,
			Instant createdAt
	) {}

	public record PagedNotificationsResponse(
			List<NotificationItemResponse> content,
			int page,
			int size,
			long totalElements,
			int totalPages,
			long unreadCount
	) {}

	public record UnreadCountResponse(long unreadCount) {}

	public record PreferenceItemDto(
			@NotBlank String notificationType,
			@NotBlank String channel,
			boolean enabled,
			boolean mandatory
	) {}

	public record UpdatePreferencesRequest(
			@NotEmpty List<PreferenceItemDto> preferences
	) {}
}
