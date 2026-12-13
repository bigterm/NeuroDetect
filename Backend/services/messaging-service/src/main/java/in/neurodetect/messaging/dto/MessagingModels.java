package in.neurodetect.messaging.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class MessagingModels {

	private MessagingModels() {}

	public record CreateOrFindThreadRequest(
			@NotNull UUID caseId,
			String threadType,
			String recipientUserId,
			String recipientDisplayName
	) {}

	public record SendMessageRequest(
			@NotBlank @Size(min = 1, max = 2000) String body,
			@Size(max = 128) String clientMessageId,
			UUID replyToMessageId
	) {}

	public record MarkReadRequest(
			UUID lastReadMessageId
	) {}

	public record CloseThreadRequest(
			@Size(max = 255) String reason
	) {}

	public record ParticipantView(
			String userId,
			String role,
			String displayName,
			boolean active,
			Instant lastReadAt
	) {}

	public record ThreadSummaryResponse(
			UUID id,
			UUID caseId,
			UUID childId,
			String caseReference,
			String threadType,
			String status,
			Instant createdAt,
			Instant lastMessageAt,
			String lastMessagePreview,
			long unreadCount,
			List<ParticipantView> participants
	) {}

	public record PagedThreadsResponse(
			List<ThreadSummaryResponse> content,
			int page,
			int size,
			long totalElements,
			int totalPages,
			long totalUnreadCount
	) {}

	public record MessageResponse(
			UUID id,
			UUID threadId,
			String senderUserId,
			String senderRole,
			String messageType,
			String body,
			String clientMessageId,
			String status,
			UUID replyToMessageId,
			Instant createdAt
	) {}

	public record PagedMessagesResponse(
			List<MessageResponse> content,
			int page,
			int size,
			long totalElements,
			int totalPages
	) {}

	public record UnreadCountResponse(long unreadCount) {}
}
