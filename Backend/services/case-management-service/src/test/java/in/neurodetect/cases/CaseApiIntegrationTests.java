package in.neurodetect.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.cases.client.IdentityAccessClient;
import in.neurodetect.cases.client.IdentityAccessClient.ChildView;
import in.neurodetect.cases.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.cases.domain.CaseRecord;
import in.neurodetect.cases.domain.CaseRepository;
import in.neurodetect.cases.domain.CaseStatus;
import in.neurodetect.cases.dto.CaseModels.CreateCaseRequest;
import in.neurodetect.cases.dto.CaseModels.UpdateCaseStatusRequest;
import in.neurodetect.cases.service.CaseService;
import in.neurodetect.cases.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.DisplayName;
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
class CaseApiIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private CaseService caseService;

	@Autowired
	private CaseRepository caseRepository;

	@MockitoBean
	private IdentityAccessClient identityClient;

	private final ObjectMapper objectMapper = new ObjectMapper();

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
	@DisplayName("Internal API creates case with valid service key, rejects without key")
	void internalCaseCreationWithServiceKey() throws Exception {
		UUID assessmentId = UUID.randomUUID();
		UUID childId = UUID.randomUUID();
		CreateCaseRequest req = new CreateCaseRequest(assessmentId, "SUB-ABC-123", childId, "caregiver-sub-1", Instant.now());

		// 1. Missing service key -> 403
		mockMvc.perform(post("/api/v1/cases/internal")
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isForbidden());

		// 2. Valid service key -> 200 OK
		mockMvc.perform(post("/api/v1/cases/internal")
				.header("X-NeuroDetect-Service-Key", "case-service-internal-test-key")
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(assessmentId.toString()))
				.andExpect(jsonPath("$.status").value("SUBMITTED"));

		assertThat(caseRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("Parent endpoint /api/v1/cases/my returns only authorized cases")
	void parentCasesEndpoint() throws Exception {
		UUID childId = UUID.randomUUID();
		CaseRecord c = caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-1", childId, "caregiver-1", Instant.now()), "SYS");

		Jwt parentJwt = buildJwt("sub-parent", "PARENT");
		when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childId, "Rohan", "2020-03-15", "Mother")));

		mockMvc.perform(get("/api/v1/cases/my")
				.with(jwt().jwt(parentJwt).authorities(new SimpleGrantedAuthority("ROLE_PARENT"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].caseReference").value(c.getCaseReference()))
				.andExpect(jsonPath("$[0].childDisplayName").value("Rohan"));
	}

	@Test
	@DisplayName("Admin can view paginated cases and update status with history")
	void adminListAndUpdateStatus() throws Exception {
		UUID childId = UUID.randomUUID();
		CaseRecord c = caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-1", childId, "caregiver-1", Instant.now()), "SYS");

		Jwt adminJwt = buildJwt("sub-admin", "ADMIN");

		// List cases
		mockMvc.perform(get("/api/v1/cases")
				.with(jwt().jwt(adminJwt).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].id").value(c.getId().toString()));

		// Update status
		UpdateCaseStatusRequest updateReq = new UpdateCaseStatusRequest(CaseStatus.AWAITING_ASSIGNMENT, "Triage completed");
		mockMvc.perform(patch("/api/v1/cases/" + c.getId() + "/status")
				.with(jwt().jwt(adminJwt).authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(updateReq)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AWAITING_ASSIGNMENT"));

		// View history
		mockMvc.perform(get("/api/v1/cases/" + c.getId() + "/history")
				.with(jwt().jwt(adminJwt).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}
}
