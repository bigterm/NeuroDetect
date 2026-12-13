package in.neurodetect.messaging.controller;

import static in.neurodetect.messaging.dto.MessagingModels.*;

import java.util.UUID;

import in.neurodetect.messaging.service.MessagingService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/messaging")
public class MessagingController {

	private final MessagingService messagingService;

	public MessagingController(MessagingService messagingService) {
		this.messagingService = messagingService;
	}

	@GetMapping("/threads")
	public PagedThreadsResponse listThreads(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "25") int size) {
		return messagingService.listThreads(jwt, page, size);
	}

	@PostMapping("/threads")
	public ThreadSummaryResponse createOrFindThread(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateOrFindThreadRequest request,
			@RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
		return messagingService.createOrFindThread(jwt, request, correlationId);
	}

	@GetMapping("/threads/{threadId}")
	public ThreadSummaryResponse getThread(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId) {
		return messagingService.getThread(jwt, threadId);
	}

	@GetMapping("/threads/{threadId}/messages")
	public PagedMessagesResponse listMessages(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return messagingService.listMessages(jwt, threadId, page, size);
	}

	@PostMapping("/threads/{threadId}/messages")
	public MessageResponse sendMessage(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId,
			@Valid @RequestBody SendMessageRequest request,
			@RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
		return messagingService.sendMessage(jwt, threadId, request, correlationId);
	}

	@PostMapping("/threads/{threadId}/read")
	public UnreadCountResponse markRead(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId,
			@RequestBody(required = false) MarkReadRequest request,
			@RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
		return messagingService.markRead(jwt, threadId, request, correlationId);
	}

	@GetMapping("/unread-count")
	public UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
		return messagingService.unreadCount(jwt);
	}

	@PostMapping("/threads/{threadId}/close")
	public ThreadSummaryResponse closeThread(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId,
			@RequestBody(required = false) CloseThreadRequest request,
			@RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
		return messagingService.closeThread(jwt, threadId, request, correlationId);
	}

	@PostMapping("/threads/{threadId}/reopen")
	public ThreadSummaryResponse reopenThread(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID threadId,
			@RequestHeader(name = "X-Correlation-ID", required = false) String correlationId) {
		return messagingService.reopenThread(jwt, threadId, correlationId);
	}

	@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@AuthenticationPrincipal Jwt jwt) {
		return messagingService.openStream(jwt);
	}
}
