package in.neurodetect.identity.access;

import static in.neurodetect.identity.access.IdentityModels.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.identity.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

class AdminPortalServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private IdentityAccessService service;

	private Jwt mockAdminJwt(String subject) {
		return Jwt.withTokenValue("mock-admin-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", "System Administrator")
				.claim("email", subject + "@neurodetect.gov.in")
				.claim("realm_access", Map.of("roles", List.of("ADMIN")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	private Jwt mockDoctorJwt(String subject, String name) {
		return Jwt.withTokenValue("mock-doc-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", subject + "@hospital.org")
				.claim("realm_access", Map.of("roles", List.of("DOCTOR")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	private Jwt mockParentJwt(String subject, String name) {
		return Jwt.withTokenValue("mock-parent-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", subject + "@family.org")
				.claim("realm_access", Map.of("roles", List.of("PARENT")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	@Test
	void parent_cannot_access_admin_endpoints() {
		Jwt parent = mockParentJwt("sub-parent-sec", "Parent User");
		service.ensureProfile(parent);

		assertThatThrownBy(() -> service.adminDashboardStats(parent))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: ADMIN");

		assertThatThrownBy(() -> service.adminGetUsers(parent, null, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class);

		assertThatThrownBy(() -> service.adminGetEligibleCases(parent))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void doctor_cannot_access_admin_endpoints() {
		Jwt doc = mockDoctorJwt("sub-doc-sec", "Dr. Specialist");
		service.ensureProfile(doc);

		assertThatThrownBy(() -> service.adminDashboardStats(doc))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: ADMIN");

		assertThatThrownBy(() -> service.adminGetDoctorsQueue(doc, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class);

		assertThatThrownBy(() -> service.adminGetAuditEvents(doc, null, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void admin_cannot_bypass_clinical_record_restrictions() {
		Jwt admin = mockAdminJwt("sub-admin-clinical-gate");
		service.ensureProfile(admin);

		// Admin calling clinical case detail must be rejected: requires DOCTOR role
		assertThatThrownBy(() -> service.doctorCaseDetail(admin, UUID.randomUUID()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Required role: DOCTOR");
	}

	@Test
	void admin_can_retrieve_dashboard_stats_and_warnings() {
		Jwt admin = mockAdminJwt("sub-admin-dash");
		Jwt parent = mockParentJwt("sub-p-dash-1", "Dash Parent");
		Jwt doc = mockDoctorJwt("sub-d-dash-1", "Dr. Dash");

		service.ensureProfile(parent);
		service.ensureProfile(doc); // default doctor status is PENDING

		AdminDashboardStats stats = service.adminDashboardStats(admin);
		assertThat(stats).isNotNull();
		assertThat(stats.parentAccounts()).isGreaterThanOrEqualTo(1);
		assertThat(stats.pendingDoctorApplications()).isGreaterThanOrEqualTo(1);
		assertThat(stats.systemWarnings()).anyMatch(w -> w.contains("awaiting verification review"));
	}

	@Test
	void admin_can_manage_users_and_suspend_or_activate() {
		Jwt admin = mockAdminJwt("sub-admin-users");
		Jwt parent = mockParentJwt("sub-p-manage", "Managed Parent");
		Profile parentProfile = service.ensureProfile(parent);

		// List users
		PagedResult<AdminUserSummary> users = service.adminGetUsers(admin, "Managed Parent", null, null, 0, 10);
		assertThat(users.items()).anyMatch(u -> u.id().equals(parentProfile.id()));

		// Get user detail
		AdminUserDetail detail = service.adminGetUserDetail(admin, parentProfile.id());
		assertThat(detail.displayName()).isEqualTo("Managed Parent");
		assertThat(detail.active()).isTrue();

		// Suspend user
		service.adminUpdateUserStatus(admin, parentProfile.id(), new AdminUserStatusUpdateRequest(false, "Investigation of terms breach"));
		AdminUserDetail suspendedDetail = service.adminGetUserDetail(admin, parentProfile.id());
		assertThat(suspendedDetail.active()).isFalse();

		// Self-suspension guard: Admin cannot suspend own account
		Profile adminProfile = service.ensureProfile(admin);
		assertThatThrownBy(() -> service.adminUpdateUserStatus(admin, adminProfile.id(), new AdminUserStatusUpdateRequest(false, "Accidental self lockout")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("cannot deactivate their own active administrative account");

		// Reactivate user
		service.adminUpdateUserStatus(admin, parentProfile.id(), new AdminUserStatusUpdateRequest(true, "Investigation cleared"));
		AdminUserDetail reactivated = service.adminGetUserDetail(admin, parentProfile.id());
		assertThat(reactivated.active()).isTrue();
	}

	@Test
	void doctor_verification_changes_are_audited_and_require_justification() {
		Jwt admin = mockAdminJwt("sub-admin-verify");
		Jwt doc = mockDoctorJwt("sub-d-verify", "Dr. Onboarding Candidate");
		Profile docProfile = service.ensureProfile(doc);

		// Submit onboarding details
		service.submitDoctorOnboarding(doc, new DoctorOnboardingRequest(
				"Dr. Candidate", "+919876543210", "MCI-VALID-999", "Pediatrics", "Govt Hospital"));

		// Approve doctor with notes
		service.adminReviewDoctorVerification(admin, docProfile.id(), new AdminDoctorVerificationRequest("APPROVED", "Verified credentials via state medical council register"));

		AdminDoctorQueueItem reviewed = service.adminGetDoctorDetail(admin, docProfile.id());
		assertThat(reviewed.doctorVerificationStatus()).isEqualTo("APPROVED");
		assertThat(reviewed.active()).isTrue();
		assertThat(reviewed.verificationNotes()).contains("state medical council register");

		// Verify audit trail recorded
		PagedResult<AdminAuditEventSummary> audit = service.adminGetAuditEvents(admin, "DOCTOR_VERIFICATION_DECIDED", null, null, 0, 10);
		assertThat(audit.items()).anyMatch(e -> e.targetId().equals(docProfile.id().toString()) && e.outcome().equals("APPROVED"));
	}

	@Test
	void case_assignment_lifecycle_and_authorization_updates() {
		Jwt admin = mockAdminJwt("sub-admin-assign");
		Jwt parent = mockParentJwt("sub-p-assign", "Assign Caregiver");
		Jwt verifiedDoc = mockDoctorJwt("sub-d-verified", "Dr. Verified Assignee");
		Jwt unverifiedDoc = mockDoctorJwt("sub-d-unverified", "Dr. Unverified");

		Profile docProfile = service.ensureProfile(verifiedDoc);
		Profile unverifiedDocProfile = service.ensureProfile(unverifiedDoc);

		// Approve verified doctor
		service.adminReviewDoctorVerification(admin, docProfile.id(), new AdminDoctorVerificationRequest("APPROVED", "Board certified"));

		// Create child profile for parent
		Child child = service.createChild(parent, new CreateChild("Aarav Assignee", LocalDate.now().minusYears(3), "Mother"));

		// 1. Cannot assign case without active caregiver consent
		assertThatThrownBy(() -> service.adminCreateAssignment(admin, new AdminCreateAssignmentRequest(child.id(), docProfile.id(), "VIEW_CASE", null)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("active caregiver consent is missing or has been withdrawn");

		// Record consent
		ConsentVersionView activeVersion = service.activeConsentVersion();
		service.recordConsent(parent, new Consent(child.id(), activeVersion.id(), null));

		// Child is eligible for assignment before active grant
		assertThat(service.adminGetEligibleCases(admin)).anyMatch(c -> c.childId().equals(child.id()));

		// 2. Cannot assign case to unverified doctor
		assertThatThrownBy(() -> service.adminCreateAssignment(admin, new AdminCreateAssignmentRequest(child.id(), unverifiedDocProfile.id(), "VIEW_CASE", null)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("doctor is not approved and active");

		// 3. Successfully assign case to verified doctor
		UUID grantId = service.adminCreateAssignment(admin, new AdminCreateAssignmentRequest(child.id(), docProfile.id(), "VIEW_CASE", null));
		assertThat(grantId).isNotNull();

		// Once assigned, case is no longer in unassigned eligible cases list
		assertThat(service.adminGetEligibleCases(admin)).noneMatch(c -> c.childId().equals(child.id()));

		// Duplicate active assignment attempt must be rejected with informative conflict
		assertThatThrownBy(() -> service.adminCreateAssignment(admin, new AdminCreateAssignmentRequest(child.id(), docProfile.id(), "VIEW_CASE", null)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("An active assignment grant already exists for this child and doctor.");

		// Verify doctor can see case in worklist
		List<DoctorCaseSummary> assignedCases = service.doctorAssignedCases(verifiedDoc, null, null, 0, 10);
		assertThat(assignedCases).anyMatch(c -> c.childDisplayName().equals("Aarav Assignee"));

		// 4. Admin revokes assignment
		service.adminRevokeAssignment(admin, grantId, "Reassigned to regional clinic");

		// Doctor immediately loses access to revoked case
		List<DoctorCaseSummary> afterRevocation = service.doctorAssignedCases(verifiedDoc, null, null, 0, 10);
		assertThat(afterRevocation).noneMatch(c -> c.childDisplayName().equals("Aarav Assignee"));

		// Once revoked, child profile returns to unassigned eligible cases list
		assertThat(service.adminGetEligibleCases(admin)).anyMatch(c -> c.childId().equals(child.id()));

		// Revocation retires the grant without preventing the same doctor from being assigned again.
		UUID reassignedGrantId = service.adminCreateAssignment(
				admin, new AdminCreateAssignmentRequest(child.id(), docProfile.id(), "REVIEW_ASSESSMENT", null));
		assertThat(reassignedGrantId).isNotEqualTo(grantId);
		assertThat(service.adminGetEligibleCases(admin)).noneMatch(c -> c.childId().equals(child.id()));
	}

	@Test
	void admin_can_query_sanitized_audit_logs_with_pagination() {
		Jwt admin = mockAdminJwt("sub-admin-audit-query");
		service.ensureProfile(admin);

		PagedResult<AdminAuditEventSummary> results = service.adminGetAuditEvents(admin, null, null, null, 0, 20);
		assertThat(results.items()).isNotEmpty();
		assertThat(results.totalElements()).isGreaterThanOrEqualTo(1);

		// Test pagination
		PagedResult<AdminAuditEventSummary> page0 = service.adminGetAuditEvents(admin, null, null, null, 0, 2);
		assertThat(page0.size()).isEqualTo(2);
		assertThat(page0.items().size()).isLessThanOrEqualTo(2);
	}
}
