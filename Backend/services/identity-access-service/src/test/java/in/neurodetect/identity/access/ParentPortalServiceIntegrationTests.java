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

class ParentPortalServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private IdentityAccessService service;

	private Jwt mockParentJwt(String subject, String name, String email) {
		return Jwt.withTokenValue("mock-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("name", name)
				.claim("email", email)
				.claim("realm_access", Map.of("roles", List.of("PARENT")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
	}

	@Test
	void caregiver_can_create_child_and_read_detail() {
		Jwt parent = mockParentJwt("sub-mom-1", "Sita Devi", "sita@example.com");

		Child child = service.createChild(parent, new CreateChild("Aarav", LocalDate.of(2021, 6, 15), "Mother"));
		assertThat(child.id()).isNotNull();
		assertThat(child.displayName()).isEqualTo("Aarav");

		ChildDetail detail = service.childDetail(parent, child.id());
		assertThat(detail.displayName()).isEqualTo("Aarav");
		assertThat(detail.relationshipType()).isEqualTo("Mother");
		assertThat(detail.hasActiveConsent()).isFalse();
		assertThat(detail.assessmentCount()).isEqualTo(0);
	}

	@Test
	void caregiver_can_update_child_profile() {
		Jwt parent = mockParentJwt("sub-mom-2", "Sunita", "sunita@example.com");

		Child child = service.createChild(parent, new CreateChild("Rohit", LocalDate.of(2020, 3, 10), "Mother"));
		ChildDetail updated = service.updateChild(parent, child.id(),
				new UpdateChild("Rohit Sharma", LocalDate.of(2020, 3, 10), "Legal Guardian"));

		assertThat(updated.displayName()).isEqualTo("Rohit Sharma");
		assertThat(updated.relationshipType()).isEqualTo("Legal Guardian");
	}

	@Test
	void start_assessment_fails_without_consent() {
		Jwt parent = mockParentJwt("sub-mom-3", "Ananya", "ananya@example.com");
		Child child = service.createChild(parent, new CreateChild("Vihaan", LocalDate.of(2021, 1, 1), "Mother"));

		assertThatThrownBy(() -> service.startChildAssessment(parent, child.id(), new StartChildAssessmentCommand("en")))
				.isInstanceOf(ConsentRequiredException.class);
	}

	@Test
	void consent_grant_and_withdrawal_lifecycle() {
		Jwt parent = mockParentJwt("sub-mom-4", "Kavita", "kavita@example.com");
		Child child = service.createChild(parent, new CreateChild("Meera", LocalDate.of(2022, 5, 20), "Mother"));

		ConsentVersionView activeVersion = service.activeConsentVersion();
		assertThat(activeVersion).isNotNull();
		assertThat(activeVersion.code()).isEqualTo("PRECLINICAL_RESEARCH_EVALUATION_V2");

		// Record consent
		UUID consentId = service.recordConsent(parent, new Consent(child.id(), activeVersion.id(), null));
		assertThat(consentId).isNotNull();

		// Consent status now active
		ConsentStatusView status = service.childConsent(parent, child.id());
		assertThat(status.hasActiveConsent()).isTrue();

		// Can now start assessment
		ChildAssessmentItem assessment = service.startChildAssessment(parent, child.id(), new StartChildAssessmentCommand("en"));
		assertThat(assessment.status()).isEqualTo("ACTIVE");
		assertThat(assessment.childDisplayName()).isEqualTo("Meera");

		// Withdraw consent
		service.withdrawConsent(parent, child.id());
		ConsentStatusView statusAfterWithdrawal = service.childConsent(parent, child.id());
		assertThat(statusAfterWithdrawal.hasActiveConsent()).isFalse();

		// Starting another assessment after withdrawal fails
		assertThatThrownBy(() -> service.startChildAssessment(parent, child.id(), new StartChildAssessmentCommand("en")))
				.isInstanceOf(ConsentRequiredException.class);
	}

	@Test
	void dashboard_stats_aggregates_parent_data() {
		Jwt parent = mockParentJwt("sub-mom-5", "Deepa", "deepa@example.com");
		Child c1 = service.createChild(parent, new CreateChild("Child One", LocalDate.of(2021, 1, 1), "Mother"));
		Child c2 = service.createChild(parent, new CreateChild("Child Two", LocalDate.of(2019, 1, 1), "Mother"));

		ConsentVersionView activeVersion = service.activeConsentVersion();
		service.recordConsent(parent, new Consent(c1.id(), activeVersion.id(), null));
		service.startChildAssessment(parent, c1.id(), new StartChildAssessmentCommand("en"));

		ParentDashboardStats stats = service.dashboardStats(parent);
		assertThat(stats.registeredChildrenCount()).isEqualTo(2);
		assertThat(stats.activeAssessmentsCount()).isEqualTo(1);
		assertThat(stats.completedAssessmentsCount()).isEqualTo(0);
		assertThat(stats.recentAssessments()).hasSize(1);
	}

	@Test
	void submitted_assessment_is_linked_to_case_and_shown_as_completed() {
		Jwt parent = mockParentJwt("sub-parent-completed", "Completed Parent", "completed@example.com");
		Child child = service.createChild(parent, new CreateChild("Completed Child", LocalDate.of(2021, 1, 1), "Mother"));
		service.recordConsent(parent, new Consent(child.id(), service.activeConsentVersion().id(), null));

		UUID assessmentId = UUID.randomUUID();
		service.startChildAssessment(parent, child.id(),
				new StartChildAssessmentCommand("en", UUID.randomUUID(), assessmentId));

		UUID caseId = UUID.randomUUID();
		service.recordAssessmentSubmission(assessmentId, caseId, "CASE-12345678");
		service.recordAssessmentSubmission(assessmentId, caseId, "CASE-12345678");

		ChildAssessmentItem completed = service.parentAssessments(parent).getFirst();
		assertThat(completed.status()).isEqualTo("COMPLETED");
		assertThat(completed.completedAt()).isNotNull();
	}

	@Test
	void cross_parent_access_is_denied() {
		Jwt parentA = mockParentJwt("sub-parent-A", "Parent A", "parentA@example.com");
		Jwt parentB = mockParentJwt("sub-parent-B", "Parent B", "parentB@example.com");

		Child childA = service.createChild(parentA, new CreateChild("Child A", LocalDate.of(2021, 1, 1), "Father"));

		// Parent B attempts to access Parent A's child -> AccessDeniedException
		assertThatThrownBy(() -> service.childDetail(parentB, childA.id()))
				.isInstanceOf(AccessDeniedException.class);

		// Parent B attempts to update Parent A's child -> AccessDeniedException
		assertThatThrownBy(() -> service.updateChild(parentB, childA.id(), new UpdateChild("Hacked", LocalDate.of(2021, 1, 1), "None")))
				.isInstanceOf(AccessDeniedException.class);

		// Parent B attempts to start assessment for Parent A's child -> AccessDeniedException
		assertThatThrownBy(() -> service.startChildAssessment(parentB, childA.id(), new StartChildAssessmentCommand("en")))
				.isInstanceOf(AccessDeniedException.class);
	}
}
