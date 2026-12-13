package in.neurodetect.notification.controller;

import static in.neurodetect.notification.dto.NotificationModels.*;

import java.util.List;
import java.util.UUID;

import in.neurodetect.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

	private final NotificationService notificationService;

	public NotificationController(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@GetMapping
	public PagedNotificationsResponse list(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "all") String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return notificationService.listForUser(jwt.getSubject(), status, page, size);
	}

	@GetMapping("/unread-count")
	public UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
		return notificationService.unreadCount(jwt.getSubject());
	}

	@PostMapping("/{id}/read")
	public NotificationItemResponse markRead(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return notificationService.markRead(jwt.getSubject(), id);
	}

	@PostMapping("/read-all")
	public UnreadCountResponse markAllRead(@AuthenticationPrincipal Jwt jwt) {
		return notificationService.markAllRead(jwt.getSubject());
	}

	@PostMapping("/{id}/archive")
	public NotificationItemResponse archive(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return notificationService.archive(jwt.getSubject(), id);
	}

	@GetMapping("/preferences")
	public List<PreferenceItemDto> getPreferences(@AuthenticationPrincipal Jwt jwt) {
		return notificationService.getPreferences(jwt.getSubject());
	}

	@PutMapping("/preferences")
	public List<PreferenceItemDto> updatePreferences(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody UpdatePreferencesRequest request) {
		return notificationService.updatePreferences(jwt.getSubject(), request);
	}

	@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter stream(@AuthenticationPrincipal Jwt jwt) {
		return notificationService.openStream(jwt.getSubject());
	}
}
