package in.neurodetect.messaging;

import static in.neurodetect.messaging.dto.MessagingModels.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import in.neurodetect.messaging.controller.MessagingController;
import in.neurodetect.messaging.security.SecurityConfig;
import in.neurodetect.messaging.service.MessagingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = MessagingController.class)
@Import(SecurityConfig.class)
class MessagingControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private MessagingService messagingService;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Test
	void adminCannotReadClinicalMessagingEndpoints() throws Exception {
		mockMvc.perform(get("/api/v1/messaging/threads")
						.with(jwt()
								.jwt(j -> j.subject("admin-1").claim("realm_access", Map.of("roles", List.of("ADMIN"))))
								.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void doctorCanListAuthorizedThreads() throws Exception {
		when(messagingService.listThreads(any(), any(Integer.class), any(Integer.class)))
				.thenReturn(new PagedThreadsResponse(List.of(), 0, 25, 0, 0, 0));

		mockMvc.perform(get("/api/v1/messaging/threads")
						.with(jwt()
								.jwt(j -> j.subject("doc-1").claim("realm_access", Map.of("roles", List.of("DOCTOR"))))
								.authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalUnreadCount").value(0));
	}
}
