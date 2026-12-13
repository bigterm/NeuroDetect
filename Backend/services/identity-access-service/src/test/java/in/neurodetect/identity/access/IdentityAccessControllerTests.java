package in.neurodetect.identity.access;

import static in.neurodetect.identity.access.IdentityModels.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.identity.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class IdentityAccessControllerTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private IdentityAccessService identityService;

	// ---- /api/v1/me ----

	@Test
	void me_requires_authentication() throws Exception {
		mockMvc.perform(get("/api/v1/me"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void me_returns_200_for_authenticated_parent() throws Exception {
		Profile profile = new Profile(UUID.randomUUID(), "sub-parent", "parent@example.com",
				"Test Parent", "+919876543210", "en", "PARENT", null, true);
		when(identityService.profile(any())).thenReturn(profile);

		mockMvc.perform(get("/api/v1/me")
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j
										.subject("sub-parent")
										.claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.displayName").value("Test Parent"));
	}

	@Test
	void update_profile_saves_and_returns_updated_profile() throws Exception {
		UpdateProfile req = new UpdateProfile("Updated Parent", "+919999988888", "hi");
		Profile updated = new Profile(UUID.randomUUID(), "sub-parent", "parent@example.com",
				"Updated Parent", "+919999988888", "hi", "PARENT", null, true);
		when(identityService.updateProfile(any(), any())).thenReturn(updated);

		mockMvc.perform(put("/api/v1/profiles/self")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.preferredLanguage").value("hi"));
	}

	// ---- /api/v1/children (POST, GET) ----

	@Test
	void create_child_requires_authentication() throws Exception {
		mockMvc.perform(post("/api/v1/children")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"displayName\":\"Aarav\",\"birthDate\":\"2021-01-01\",\"relationshipType\":\"parent\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void create_child_returns_201_for_parent() throws Exception {
		Child child = new Child(UUID.randomUUID(), "Aarav", LocalDate.of(2021, 1, 1), "parent");
		when(identityService.createChild(any(Jwt.class), any(CreateChild.class))).thenReturn(child);

		CreateChild request = new CreateChild("Aarav", LocalDate.of(2021, 1, 1), "parent");
		mockMvc.perform(post("/api/v1/children")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j
										.subject("sub-parent")
										.claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.displayName").value("Aarav"));
	}

	@Test
	void child_detail_returns_profile_and_consent_status() throws Exception {
		UUID childId = UUID.randomUUID();
		ChildDetail detail = new ChildDetail(childId, "Aarav", LocalDate.of(2021, 1, 1), "Mother", true, Instant.now(), 2);
		when(identityService.childDetail(any(), eq(childId))).thenReturn(detail);

		mockMvc.perform(get("/api/v1/children/" + childId)
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.displayName").value("Aarav"))
				.andExpect(jsonPath("$.hasActiveConsent").value(true))
				.andExpect(jsonPath("$.assessmentCount").value(2));
	}

	@Test
	void create_child_is_forbidden_for_doctor() throws Exception {
		CreateChild request = new CreateChild("Aarav", LocalDate.of(2021, 1, 1), "parent");
		mockMvc.perform(post("/api/v1/children")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(request))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))
								.jwt(j -> j
										.subject("sub-doctor")
										.claim("realm_access", Map.of("roles", List.of("DOCTOR"))))))
				.andExpect(status().isForbidden());
	}

	// ---- Consent endpoints ----

	@Test
	void active_consent_version_returns_latest() throws Exception {
		UUID versionId = UUID.randomUUID();
		ConsentVersionView view = new ConsentVersionView(versionId, "DEV_V1", 1, "Development Consent", "Terms...", Instant.now());
		when(identityService.activeConsentVersion()).thenReturn(view);

		mockMvc.perform(get("/api/v1/consents/active-version")
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("DEV_V1"));
	}

	@Test
	void withdraw_consent_calls_service_and_returns_204() throws Exception {
		UUID childId = UUID.randomUUID();
		mockMvc.perform(post("/api/v1/consents/children/" + childId + "/withdraw")
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isNoContent());
	}

	// ---- Assessment endpoints ----

	@Test
	void start_assessment_creates_and_returns_child_assessment_item() throws Exception {
		UUID childId = UUID.randomUUID();
		UUID conversationId = UUID.randomUUID();
		ChildAssessmentItem item = new ChildAssessmentItem(UUID.randomUUID(), childId, "Aarav", conversationId, UUID.randomUUID(), "ACTIVE", Instant.now(), null);
		when(identityService.startChildAssessment(any(), eq(childId), any())).thenReturn(item);

		mockMvc.perform(post("/api/v1/children/" + childId + "/assessments/start")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(new StartChildAssessmentCommand("en")))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.conversationId").value(conversationId.toString()));
	}

	@Test
	void dashboard_stats_returns_aggregated_metrics() throws Exception {
		ParentDashboardStats stats = new ParentDashboardStats("Priya Sharma", 2, 1, 1, List.of());
		when(identityService.dashboardStats(any())).thenReturn(stats);

		mockMvc.perform(get("/api/v1/parent/dashboard/stats")
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j.subject("sub-parent").claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.caregiverName").value("Priya Sharma"))
				.andExpect(jsonPath("$.registeredChildrenCount").value(2))
				.andExpect(jsonPath("$.activeAssessmentsCount").value(1));
	}

	// ---- /api/v1/admin/doctors/decision ----

	@Test
	void admin_doctor_decision_requires_admin_role() throws Exception {
		DoctorDecision decision = new DoctorDecision(UUID.randomUUID(), true);
		mockMvc.perform(post("/api/v1/admin/doctors/decision")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(decision))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_PARENT"))
								.jwt(j -> j
										.subject("sub-parent")
										.claim("realm_access", Map.of("roles", List.of("PARENT"))))))
				.andExpect(status().isForbidden());
	}

	@Test
	void admin_doctor_decision_allowed_for_admin() throws Exception {
		DoctorDecision decision = new DoctorDecision(UUID.randomUUID(), true);
		mockMvc.perform(post("/api/v1/admin/doctors/decision")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(decision))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
								.jwt(j -> j
										.subject("sub-admin")
										.claim("realm_access", Map.of("roles", List.of("ADMIN"))))))
				.andExpect(status().isNoContent());
	}

	// ---- /api/v1/admin/assignments ----

	@Test
	void admin_create_assignment_returns_409_when_active_grant_already_exists() throws Exception {
		UUID childId = UUID.randomUUID();
		UUID doctorId = UUID.randomUUID();
		AdminCreateAssignmentRequest req = new AdminCreateAssignmentRequest(childId, doctorId, "VIEW_CASE", null);

		when(identityService.adminCreateAssignment(any(), any()))
				.thenThrow(new IllegalArgumentException("An active assignment grant already exists for this child and doctor."));

		mockMvc.perform(post("/api/v1/admin/assignments")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
								.jwt(j -> j.subject("sub-admin").claim("realm_access", Map.of("roles", List.of("ADMIN"))))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ASSIGNMENT_CONFLICT"))
				.andExpect(jsonPath("$.message").value("An active assignment grant already exists for this child and doctor."));
	}

	@Test
	void admin_create_assignment_returns_201_on_success() throws Exception {
		UUID childId = UUID.randomUUID();
		UUID doctorId = UUID.randomUUID();
		UUID grantId = UUID.randomUUID();
		AdminCreateAssignmentRequest req = new AdminCreateAssignmentRequest(childId, doctorId, "VIEW_CASE", null);

		when(identityService.adminCreateAssignment(any(), any())).thenReturn(grantId);

		mockMvc.perform(post("/api/v1/admin/assignments")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req))
						.with(jwt()
								.authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
								.jwt(j -> j.subject("sub-admin").claim("realm_access", Map.of("roles", List.of("ADMIN"))))))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(grantId.toString()));
	}
}
