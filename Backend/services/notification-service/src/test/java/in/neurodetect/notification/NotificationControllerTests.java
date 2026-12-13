package in.neurodetect.notification;

import static in.neurodetect.notification.dto.NotificationModels.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.notification.controller.NotificationController;
import in.neurodetect.notification.controller.NotificationInternalController;
import in.neurodetect.notification.security.SecurityConfig;
import in.neurodetect.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {NotificationController.class, NotificationInternalController.class})
@Import(SecurityConfig.class)
class NotificationControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NotificationService notificationService;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Test
	void rejectsInternalEventWithoutServiceKey() throws Exception {
		String body = """
				{
				  "eventId": "evt-1",
				  "eventType": "case.doctor.assigned.v1",
				  "eventVersion": 1,
				  "occurredAt": "2026-12-13T10:00:00Z",
				  "producerService": "case-management-service",
				  "recipientUserIds": ["doc-1"]
				}
				""";
		mockMvc.perform(post("/api/v1/notifications/internal/events")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("SERVICE_AUTHORIZATION_REQUIRED"));
	}

	@Test
	void acceptsInternalEventWithValidServiceKey() throws Exception {
		when(notificationService.ingestEvent(any()))
				.thenReturn(new EventIngestionResponse("evt-1", "PROCESSED", 1));

		String body = """
				{
				  "eventId": "evt-1",
				  "eventType": "report.released.v1",
				  "eventVersion": 1,
				  "occurredAt": "2026-12-13T10:00:00Z",
				  "producerService": "report-service",
				  "recipientUserIds": ["parent-1"]
				}
				""";
		mockMvc.perform(post("/api/v1/notifications/internal/events")
						.header(NotificationInternalController.SERVICE_KEY_HEADER, "notification-service-internal-secret-2026")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PROCESSED"))
				.andExpect(jsonPath("$.notificationsCreated").value(1));
	}

	@Test
	void listsAuthenticatedUserNotifications() throws Exception {
		UUID id = UUID.randomUUID();
		when(notificationService.listForUser("doc-123", "all", 0, 20))
				.thenReturn(new PagedNotificationsResponse(
						List.of(new NotificationItemResponse(
								id, "CASE_ASSIGNED", "New patient assigned",
								"A clinical case has been assigned to you for review.",
								"IMPORTANT", "CASE", "case-1", "/doctor/reviews",
								false, null, false, Instant.now())),
						0, 20, 1, 1, 1));

		mockMvc.perform(get("/api/v1/notifications")
						.with(jwt()
								.jwt(j -> j.subject("doc-123").claim("realm_access", Map.of("roles", List.of("DOCTOR"))))
								.authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(1))
				.andExpect(jsonPath("$.content[0].notificationType").value("CASE_ASSIGNED"));
	}
}
