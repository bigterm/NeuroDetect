package in.neurodetect.assessment.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.client.IdentityAccessClient;
import in.neurodetect.assessment.client.IdentityAccessClient.ChildView;
import in.neurodetect.assessment.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.assessment.screening.ScreeningDtos.StartScreeningSessionRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.SubmitResponseRequest;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
@TestPropertySource(properties = {"neurodetect.security.enabled=true"})
class ScreeningSessionSecurityIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private IdentityAccessClient identityClient;

	private Jwt buildJwt(String subject, String role) {
		return Jwt.withTokenValue("mock-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("realm_access", Map.of("roles", List.of(role)))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(600))
				.build();
	}

	@Test
	@DisplayName("IDOR Prevention: Parent B receives 403 Forbidden when attempting to access Parent A's screening")
	void preventCrossPatientIdorAccess() throws Exception {
		UUID childA = UUID.randomUUID();
		UUID childB = UUID.randomUUID();

		Jwt parentAJwt = buildJwt("parent-a-sub", "PARENT");
		Jwt parentBJwt = buildJwt("parent-b-sub", "PARENT");
		Jwt doctorJwt = buildJwt("doctor-sub", "DOCTOR");
		Jwt adminJwt = buildJwt("admin-sub", "ADMIN");

		when(identityClient.getParentChildren(parentAJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childA, "Child A", "2021-01-01", "Mother")));
		when(identityClient.getParentChildren(parentBJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childB, "Child B", "2021-05-15", "Father")));
		when(identityClient.getDoctorAssignedCases(doctorJwt.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(UUID.randomUUID(), "CASE-101", "Child A", "PENDING", true)));

		// 1. Parent A starts screening session for Child A -> 201 Created
		StartScreeningSessionRequest reqA = new StartScreeningSessionRequest(
				childA,
				"DEV-SYNTHETIC-ADAPTIVE",
				1,
				"CAREGIVER",
				36,
				"District East",
				Set.of(PresentingConcern.SOCIAL_COMMUNICATION));

		MvcResult createResult = mockMvc.perform(post("/api/v1/screenings/sessions")
						.with(jwt().jwt(parentAJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(reqA)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.patientId").value(childA.toString()))
				.andReturn();

		UUID sessionIdA = UUID.fromString(
				objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asText());

		// 2. Parent B attempts to start a screening for Child A -> 403 Forbidden
		mockMvc.perform(post("/api/v1/screenings/sessions")
						.with(jwt().jwt(parentBJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(reqA)))
				.andExpect(status().isForbidden());

		// 3. Parent B attempts to get Parent A's session -> 403 Forbidden
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA)
						.with(jwt().jwt(parentBJwt)))
				.andExpect(status().isForbidden());

		// 4. Parent B attempts to get next question for Parent A's session -> 403 Forbidden
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA + "/next-question")
						.with(jwt().jwt(parentBJwt)))
				.andExpect(status().isForbidden());

		// 5. Parent B attempts to submit response to Parent A's session -> 403 Forbidden
		SubmitResponseRequest tamperAttempt = new SubmitResponseRequest(
				"YES",
				"Tampered answer",
				"CAREGIVER_SELECTED",
				UUID.randomUUID().toString());

		mockMvc.perform(put("/api/v1/screenings/sessions/" + sessionIdA + "/responses/Q1")
						.with(jwt().jwt(parentBJwt))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(tamperAttempt)))
				.andExpect(status().isForbidden());

		// 6. Parent B attempts to complete Parent A's session -> 403 Forbidden
		mockMvc.perform(post("/api/v1/screenings/sessions/" + sessionIdA + "/complete")
						.with(jwt().jwt(parentBJwt)))
				.andExpect(status().isForbidden());

		// 7. Parent B attempts to access multimodal overview for Parent A's session -> 403 Forbidden
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA + "/multimodal")
						.with(jwt().jwt(parentBJwt)))
				.andExpect(status().isForbidden());

		// 8. Parent A can successfully access Child A's session -> 200 OK
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA)
						.with(jwt().jwt(parentAJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(sessionIdA.toString()))
				.andExpect(jsonPath("$.patientId").value(childA.toString()));

		// 9. Parent A can access Child A's multimodal overview -> 200 OK
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA + "/multimodal")
						.with(jwt().jwt(parentAJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(sessionIdA.toString()));

		// 10. Doctor can access Child A's screening review -> 200 OK
		mockMvc.perform(get("/api/v1/doctor/screenings/" + sessionIdA + "/review")
						.with(jwt().jwt(doctorJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionIdA.toString()));

		// 11. Doctor can access multimodal overview -> 200 OK
		mockMvc.perform(get("/api/v1/doctor/screenings/" + sessionIdA + "/multimodal")
						.with(jwt().jwt(doctorJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(sessionIdA.toString()));

		// 12. Admin can access session -> 200 OK
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionIdA)
						.with(jwt().jwt(adminJwt)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(sessionIdA.toString()));
	}
}
