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

class DoctorPortalServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private IdentityAccessService service;

	private Jwt mockDoctorJwt(String subject, String name, String email) {
		return Jwt.withTokenValue("mock-doc-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", email)
				.claim("realm_access", Map.of("roles", List.of("DOCTOR")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	private Jwt mockParentJwt(String subject, String name, String email) {
		return Jwt.withTokenValue("mock-parent-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", email)
				.claim("realm_access", Map.of("roles", List.of("PARENT")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	private Jwt mockAdminJwt(String subject) {
		return Jwt.withTokenValue("mock-admin-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", "Admin")
				.claim("email", "admin@example.com")
				.claim("realm_access", Map.of("roles", List.of("ADMIN")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	@Test
	void pending_doctor_cannot_access_cases() {
		Jwt doc = mockDoctorJwt("sub-doc-pending", "Dr. Pending", "pending@hospital.org");
		// Ensure profile created (default is PENDING)
		Profile profile = service.ensureProfile(doc);
		assertThat(profile.doctorVerificationStatus()).isEqualTo("PENDING");

		// Cannot access assigned cases list
		assertThatThrownBy(() -> service.doctorAssignedCases(doc, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not verified");

		// Cannot access case detail
		assertThatThrownBy(() -> service.doctorCaseDetail(doc, UUID.randomUUID()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not verified");
	}

	@Test
	void suspended_doctor_loses_access() {
		Jwt doc = mockDoctorJwt("sub-doc-susp", "Dr. Suspended", "susp@hospital.org");
		Profile profile = service.ensureProfile(doc);
		Jwt admin = mockAdminJwt("sub-admin-1");

		// Admin suspends doctor
		service.decideDoctorVerification(admin, new DoctorVerificationDecision(profile.id(), "SUSPENDED", "Licence check pending"));

		assertThatThrownBy(() -> service.doctorAssignedCases(doc, null, null, 0, 10))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void submitting_onboarding_does_not_auto_approve_doctor() {
		Jwt doc = mockDoctorJwt("sub-doc-onboard", "Dr. Onboard", "onboard@hospital.org");

		Profile submitted = service.submitDoctorOnboarding(doc, new DoctorOnboardingRequest(
				"Dr. Onboard User",
				"+919876543210",
				"MCI-12345-REG",
				"Paediatric Neurology",
				"Apollo Hospital"
		));

		assertThat(submitted.doctorVerificationStatus()).isEqualTo("PENDING");
		assertThat(submitted.medicalRegistrationNumber()).isEqualTo("MCI-12345-REG");
		assertThat(submitted.specialty()).isEqualTo("Paediatric Neurology");
	}

	@Test
	void verified_doctor_can_view_assigned_case_and_details() {
		Jwt doc = mockDoctorJwt("sub-doc-approved", "Dr. Gupta", "gupta@hospital.org");
		Profile docProfile = service.ensureProfile(doc);
		Jwt admin = mockAdminJwt("sub-admin-2");

		// Admin approves doctor
		service.decideDoctorVerification(admin, new DoctorVerificationDecision(docProfile.id(), "APPROVED", "Credentials verified"));

		// Parent creates child and grants consent
		Jwt parent = mockParentJwt("sub-parent-1", "Aarav Mom", "mom@example.com");
		Child child = service.createChild(parent, new CreateChild("Aarav", LocalDate.of(2021, 5, 10), "Mother"));
		ConsentVersionView consentVersion = service.activeConsentVersion();
		service.recordConsent(parent, new Consent(child.id(), consentVersion.id(), null));

		// Admin assigns case to doctor
		UUID grantId = service.grantAccess(admin, new AccessGrant(child.id(), docProfile.id(), "VIEW_CASE", Instant.now().plusSeconds(86400)));

		// Doctor views cases
		List<DoctorCaseSummary> cases = service.doctorAssignedCases(doc, null, null, 0, 10);
		assertThat(cases).hasSize(1);
		assertThat(cases.getFirst().caseId()).isEqualTo(grantId);
		assertThat(cases.getFirst().childDisplayName()).isEqualTo("Aarav");
		assertThat(cases.getFirst().consentActive()).isTrue();

		// Doctor views case details
		DoctorCaseDetail detail = service.doctorCaseDetail(doc, grantId);
		assertThat(detail.caseId()).isEqualTo(grantId);
		assertThat(detail.childDisplayName()).isEqualTo("Aarav");
		assertThat(detail.consentActive()).isTrue();
		assertThat(detail.permission()).isEqualTo("VIEW_CASE");
	}

	@Test
	void doctor_a_cannot_access_doctor_b_assigned_case() {
		Jwt docA = mockDoctorJwt("sub-doc-A", "Dr. A", "dra@hospital.org");
		Profile docAProfile = service.ensureProfile(docA);
		Jwt docB = mockDoctorJwt("sub-doc-B", "Dr. B", "drb@hospital.org");
		Profile docBProfile = service.ensureProfile(docB);
		Jwt admin = mockAdminJwt("sub-admin-3");

		service.decideDoctorVerification(admin, new DoctorVerificationDecision(docAProfile.id(), "APPROVED", "OK"));
		service.decideDoctorVerification(admin, new DoctorVerificationDecision(docBProfile.id(), "APPROVED", "OK"));

		// Child and consent
		Jwt parent = mockParentJwt("sub-parent-2", "Parent", "parent@example.com");
		Child child = service.createChild(parent, new CreateChild("Kid", LocalDate.of(2020, 1, 1), "Father"));
		service.recordConsent(parent, new Consent(child.id(), service.activeConsentVersion().id(), null));

		// Grant assigned ONLY to Doctor A
		UUID grantIdForA = service.grantAccess(admin, new AccessGrant(child.id(), docAProfile.id(), "VIEW_CASE", null));

		// Doctor B cannot access Doctor A's case
		assertThatThrownBy(() -> service.doctorCaseDetail(docB, grantIdForA))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void consent_withdrawal_blocks_case_access_for_assigned_doctor() {
		Jwt doc = mockDoctorJwt("sub-doc-cw", "Dr. ConsentWatch", "cw@hospital.org");
		Profile docProfile = service.ensureProfile(doc);
		Jwt admin = mockAdminJwt("sub-admin-4");
		service.decideDoctorVerification(admin, new DoctorVerificationDecision(docProfile.id(), "APPROVED", "OK"));

		Jwt parent = mockParentJwt("sub-parent-3", "Parent", "parent@example.com");
		Child child = service.createChild(parent, new CreateChild("Child CW", LocalDate.of(2021, 2, 2), "Mother"));
		service.recordConsent(parent, new Consent(child.id(), service.activeConsentVersion().id(), null));

		UUID grantId = service.grantAccess(admin, new AccessGrant(child.id(), docProfile.id(), "VIEW_CASE", null));

		// Doctor can view initially
		assertThat(service.doctorCaseDetail(doc, grantId)).isNotNull();

		// Caregiver withdraws consent
		service.withdrawConsent(parent, child.id());

		// Doctor can no longer access case details
		assertThatThrownBy(() -> service.doctorCaseDetail(doc, grantId))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("consent");

		// Case disappears from assigned cases list
		assertThat(service.doctorAssignedCases(doc, null, null, 0, 10)).isEmpty();
	}
}
