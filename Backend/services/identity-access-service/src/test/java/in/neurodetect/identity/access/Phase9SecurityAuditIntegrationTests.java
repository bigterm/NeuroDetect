package in.neurodetect.identity.access;

import static in.neurodetect.identity.access.IdentityModels.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.identity.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class Phase9SecurityAuditIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private IdentityAccessService service;

	@Autowired
	private MockMvc mockMvc;

	// Synthetic Test Accounts
	private Jwt parentA;
	private Jwt parentB;
	private Jwt doctorAApproved;
	private Jwt doctorBPending;
	private Jwt adminA;

	private Jwt buildJwt(String subject, String name, String email, String role) {
		return Jwt.withTokenValue("mock-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", email)
				.claim("realm_access", Map.of("roles", List.of(role)))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(600))
				.build();
	}

	@BeforeEach
	void setupSyntheticUsers() {
		parentA = buildJwt("sub-parent-a", "Parent Alice", "parentA@test.org", "PARENT");
		parentB = buildJwt("sub-parent-b", "Parent Bob", "parentB@test.org", "PARENT");
		doctorAApproved = buildJwt("sub-doctor-a", "Dr. Approved Alice", "dr.a@hospital.org", "DOCTOR");
		doctorBPending = buildJwt("sub-doctor-b", "Dr. Pending Bob", "dr.b@hospital.org", "DOCTOR");
		adminA = buildJwt("sub-admin-a", "Admin Alex", "adminA@neurodetect.gov.in", "ADMIN");

		service.ensureProfile(parentA);
		service.ensureProfile(parentB);
		Profile docA = service.ensureProfile(doctorAApproved);
		service.ensureProfile(doctorBPending);
		service.ensureProfile(adminA);

		// Approve Doctor A explicitly via Admin A
		service.adminReviewDoctorVerification(adminA, docA.id(),
				new AdminDoctorVerificationRequest("APPROVED", "Verified via State Medical Council official portal"));
	}

	@Test
	@DisplayName("PROVE 1: Parent A cannot see Parent B's children, assessments, or conversations")
	void parentA_cannot_see_parentB_children_or_assessments() {
		// Parent B creates a child
		Child childB = service.createChild(parentB, new CreateChild("Bob Junior", LocalDate.now().minusYears(4), "Father"));
		ConsentVersionView version = service.activeConsentVersion();
		service.recordConsent(parentB, new Consent(childB.id(), version.id(), null));

		// Parent A tries to access Child B directly
		assertThatThrownBy(() -> service.childDetail(parentA, childB.id()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("unauthorized");

		// Parent A queries their children list — Child B must NOT appear
		List<Child> parentAChildren = service.children(parentA);
		assertThat(parentAChildren).noneMatch(c -> c.id().equals(childB.id()));

		// Parent A tries to query Child B's assessments
		assertThatThrownBy(() -> service.childAssessments(parentA, childB.id()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Not an authorized caregiver");
	}

	@Test
	@DisplayName("PROVE 2: Parent cannot access doctor or admin APIs")
	void parent_cannot_access_doctor_or_admin_apis() {
		// Parent calling Doctor APIs
		assertThatThrownBy(() -> service.doctorAssignedCases(parentA, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: DOCTOR");

		assertThatThrownBy(() -> service.doctorCaseDetail(parentA, UUID.randomUUID()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: DOCTOR");

		// Parent calling Admin APIs
		assertThatThrownBy(() -> service.adminDashboardStats(parentA))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: ADMIN");

		assertThatThrownBy(() -> service.adminGetUsers(parentA, null, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: ADMIN");

		assertThatThrownBy(() -> service.adminGetDoctorsQueue(parentA, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: ADMIN");
	}

	@Test
	@DisplayName("PROVE 3: Pending Doctor B cannot access assigned cases")
	void pending_doctorB_cannot_access_cases() {
		Profile docB = service.profile(doctorBPending.getSubject());
		assertThat(docB.doctorVerificationStatus()).isEqualTo("PENDING");

		// Pending doctor calling assigned cases list
		assertThatThrownBy(() -> service.doctorAssignedCases(doctorBPending, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Doctor account is not verified and active");

		// Pending doctor calling case details
		assertThatThrownBy(() -> service.doctorCaseDetail(doctorBPending, UUID.randomUUID()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Doctor account is not verified and active");
	}

	@Test
	@DisplayName("PROVE 4: Doctor A sees only assigned permitted cases and cannot access unassigned cases")
	void doctorA_sees_only_assigned_permitted_cases() {
		Profile docA = service.profile(doctorAApproved.getSubject());

		// Create Child A for Parent A with consent
		Child childA = service.createChild(parentA, new CreateChild("Alice Child", LocalDate.now().minusYears(3), "Mother"));
		ConsentVersionView version = service.activeConsentVersion();
		service.recordConsent(parentA, new Consent(childA.id(), version.id(), null));

		// Create Child B for Parent B with consent (NOT assigned to Doctor A)
		Child childB = service.createChild(parentB, new CreateChild("Bob Child", LocalDate.now().minusYears(2), "Father"));
		service.recordConsent(parentB, new Consent(childB.id(), version.id(), null));

		// Admin A assigns Child A to Doctor A
		UUID grantA = service.adminCreateAssignment(adminA, new AdminCreateAssignmentRequest(childA.id(), docA.id(), "VIEW_CASE", null));
		assertThat(grantA).isNotNull();

		// Doctor A queries assigned worklist
		List<DoctorCaseSummary> docACases = service.doctorAssignedCases(doctorAApproved, null, null, 0, 10);
		assertThat(docACases).hasSize(1);
		assertThat(docACases.getFirst().childDisplayName()).isEqualTo("Alice Child");

		// Doctor A can view assigned Child A details
		DoctorCaseDetail detailA = service.doctorCaseDetail(doctorAApproved, grantA);
		assertThat(detailA).isNotNull();
		assertThat(detailA.childDisplayName()).isEqualTo("Alice Child");

		// Doctor A tries to access unassigned random or non-assigned case
		UUID unassignedGrantId = UUID.randomUUID();
		assertThatThrownBy(() -> service.doctorCaseDetail(doctorAApproved, unassignedGrantId))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Case not assigned to this doctor or access unauthorized");
	}

	@Test
	@DisplayName("PROVE 5: Admin can perform authorized management actions but cannot automatically view private clinical data")
	void admin_can_perform_management_actions_but_cannot_view_private_clinical_data() {
		// Admin can access operational dashboard stats
		AdminDashboardStats stats = service.adminDashboardStats(adminA);
		assertThat(stats).isNotNull();
		assertThat(stats.parentAccounts()).isGreaterThanOrEqualTo(2);

		// Admin can query user directory
		PagedResult<AdminUserSummary> users = service.adminGetUsers(adminA, null, null, null, 0, 10);
		assertThat(users.items()).isNotEmpty();

		// Admin attempts to query private clinical questionnaire details: blocked!
		assertThatThrownBy(() -> service.doctorCaseDetail(adminA, UUID.randomUUID()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: DOCTOR");
	}

	@Test
	@DisplayName("PROVE 6: Direct API / Unauthenticated / Cross-role requests are rejected")
	void direct_api_access_protection() throws Exception {
		// 1. Unauthenticated request to protected endpoint -> 401 Unauthorized
		mockMvc.perform(get("/api/v1/me"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/v1/admin/dashboard/stats"))
				.andExpect(status().isUnauthorized());

		// 2. Parent attempting to call Admin endpoint via HTTP -> 403 Forbidden
		mockMvc.perform(get("/api/v1/admin/dashboard/stats")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PARENT"))))
				.andExpect(status().isForbidden());

		// 3. Doctor attempting to call Admin endpoint via HTTP -> 403 Forbidden
		mockMvc.perform(get("/api/v1/admin/users")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DOCTOR"))))
				.andExpect(status().isForbidden());

		// 4. Admin attempting to call Doctor clinical cases via HTTP -> 403 Forbidden
		mockMvc.perform(get("/api/v1/doctor/cases")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("PROVE 7: Consent withdrawal immediately blocks new data collection and revokes clinical access")
	void consent_withdrawal_blocks_new_data_collection_and_clinical_access() {
		Profile docA = service.profile(doctorAApproved.getSubject());

		// Parent A creates child and gives consent
		Child childA = service.createChild(parentA, new CreateChild("Consent Test Child", LocalDate.now().minusYears(3), "Mother"));
		ConsentVersionView version = service.activeConsentVersion();
		service.recordConsent(parentA, new Consent(childA.id(), version.id(), null));

		// Assignment created
		UUID grantId = service.adminCreateAssignment(adminA, new AdminCreateAssignmentRequest(childA.id(), docA.id(), "VIEW_CASE", null));

		// Case detail is accessible before consent withdrawal
		DoctorCaseDetail activeDetail = service.doctorCaseDetail(doctorAApproved, grantId);
		assertThat(activeDetail.consentActive()).isTrue();

		// Parent A withdraws consent
		service.withdrawConsent(parentA, childA.id());

		// 1. Starting a new assessment must be blocked immediately
		assertThatThrownBy(() -> service.startChildAssessment(parentA, childA.id(), new StartChildAssessmentCommand("en")))
				.isInstanceOf(ConsentRequiredException.class)
				.hasMessageContaining("Active caregiver consent is required before assessment data can be collected");

		// 2. Assigned doctor attempting to view case details must be blocked immediately
		assertThatThrownBy(() -> service.doctorCaseDetail(doctorAApproved, grantId))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Active caregiver consent is missing or withdrawn");
	}

	@Test
	@DisplayName("PROVE 8: Revoked roles, accounts, or assignments cannot retain inappropriate access")
	void revoked_roles_or_assignments_cannot_retain_access() {
		Profile docA = service.profile(doctorAApproved.getSubject());

		// Child with consent assigned to Doctor A
		Child child = service.createChild(parentA, new CreateChild("Lifecycle Child", LocalDate.now().minusYears(4), "Mother"));
		ConsentVersionView version = service.activeConsentVersion();
		service.recordConsent(parentA, new Consent(child.id(), version.id(), null));
		UUID grantId = service.adminCreateAssignment(adminA, new AdminCreateAssignmentRequest(child.id(), docA.id(), "VIEW_CASE", null));

		// Access works
		assertThat(service.doctorCaseDetail(doctorAApproved, grantId)).isNotNull();

		// SCENARIO 1: Admin suspends Doctor A's account
		service.adminReviewDoctorVerification(adminA, docA.id(),
				new AdminDoctorVerificationRequest("SUSPENDED", "Suspension for credential audit"));

		assertThatThrownBy(() -> service.doctorAssignedCases(doctorAApproved, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Doctor account is not verified and active");

		assertThatThrownBy(() -> service.doctorCaseDetail(doctorAApproved, grantId))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Doctor account is not verified and active");

		// SCENARIO 2: Reactivate Doctor A, but revoke the specific case assignment grant
		service.adminReviewDoctorVerification(adminA, docA.id(),
				new AdminDoctorVerificationRequest("APPROVED", "Audit cleared"));

		service.adminRevokeAssignment(adminA, grantId, "Reassigned to another clinic");

		// Doctor A is active, but the specific case assignment is revoked -> access denied
		assertThatThrownBy(() -> service.doctorCaseDetail(doctorAApproved, grantId))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Case not assigned to this doctor or access unauthorized");

		List<DoctorCaseSummary> remainingCases = service.doctorAssignedCases(doctorAApproved, null, null, 0, 10);
		assertThat(remainingCases).noneMatch(c -> c.caseId().equals(grantId));
	}

	@Test
	@DisplayName("Flaw Remediation 1: Multi-role token (PARENT + DOCTOR) resolves to DOCTOR without lockout")
	void multi_role_hierarchy_resolves_without_collision() {
		Jwt dualRoleDoctor = Jwt.withTokenValue("mock-token-dual")
				.header("alg", "none")
				.subject("sub-doctor-dual")
				.claim("name", "Dr. Dual Role")
				.claim("email", "dr.dual@hospital.org")
				.claim("realm_access", Map.of("roles", List.of("PARENT", "DOCTOR")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(600))
				.build();

		Profile profile = service.ensureProfile(dualRoleDoctor);
		assertThat(profile.accountType()).isEqualTo("DOCTOR");
		assertThat(profile.doctorVerificationStatus()).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("Flaw Remediation 2: Suspended doctor cannot self-reactivate via onboarding")
	void suspended_doctor_cannot_self_reactivate_via_onboarding() {
		Profile doc = service.ensureProfile(doctorAApproved);
		service.adminReviewDoctorVerification(adminA, doc.id(),
				new AdminDoctorVerificationRequest("SUSPENDED", "Suspension for disciplinary review"));

		assertThatThrownBy(() -> service.submitDoctorOnboarding(doctorAApproved,
				new DoctorOnboardingRequest("Dr. Alice Renamed", "+91 99999 88888", "MCI-99999", "Pediatrics", "Apollo Hospital")))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Doctor account is suspended");
	}
}
