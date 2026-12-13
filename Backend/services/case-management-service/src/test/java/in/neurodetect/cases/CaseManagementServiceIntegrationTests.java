package in.neurodetect.cases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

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
import in.neurodetect.cases.domain.CaseStatusHistory;
import in.neurodetect.cases.domain.CaseStatusHistoryRepository;
import in.neurodetect.cases.dto.CaseModels.CaseDetailResponse;
import in.neurodetect.cases.dto.CaseModels.CaseStatusHistoryItem;
import in.neurodetect.cases.dto.CaseModels.CaseSummaryResponse;
import in.neurodetect.cases.dto.CaseModels.CreateCaseRequest;
import in.neurodetect.cases.dto.CaseModels.PagedResult;
import in.neurodetect.cases.dto.CaseModels.UpdateCaseStatusRequest;
import in.neurodetect.cases.exception.ApiException;
import in.neurodetect.cases.service.CaseService;
import in.neurodetect.cases.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class CaseManagementServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private CaseService caseService;

	@Autowired
	private CaseRepository caseRepository;

	@Autowired
	private CaseStatusHistoryRepository historyRepository;

	@MockitoBean
	private IdentityAccessClient identityClient;

	private Jwt mockJwt(String subject, String role) {
		return Jwt.withTokenValue("mock-token-" + subject)
				.header("alg", "none")
				.subject(subject)
				.claim("realm_access", Map.of("roles", List.of(role)))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(600))
				.build();
	}

	@Test
	@DisplayName("1. Real assessment submission creates one case, and duplicate submission is idempotent")
	void idempotentCaseCreation() {
		UUID assessmentId = UUID.randomUUID();
		UUID childId = UUID.randomUUID();
		String submissionRef = "SUB-HASH-9988";

		CreateCaseRequest req = new CreateCaseRequest(assessmentId, submissionRef, childId, "caregiver-sub-1", Instant.now());
		CaseRecord created = caseService.createOrGetCase(req, "TEST_SYSTEM");

		assertThat(created).isNotNull();
		assertThat(created.getId()).isNotNull();
		assertThat(created.getCaseReference()).startsWith("CASE-");
		assertThat(created.getStatus()).isEqualTo(CaseStatus.SUBMITTED);
		assertThat(created.getAssessmentId()).isEqualTo(assessmentId);

		// Duplicate creation
		CaseRecord duplicate = caseService.createOrGetCase(req, "TEST_SYSTEM");
		assertThat(duplicate.getId()).isEqualTo(created.getId());
		assertThat(duplicate.getCaseReference()).isEqualTo(created.getCaseReference());
		assertThat(caseRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("2. Parent sees only cases for authorized children")
	void parentCaseIsolation() {
		UUID childAlice = UUID.randomUUID();
		UUID childBob = UUID.randomUUID();

		caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-1", childAlice, "caregiver-alice", Instant.now()), "SYS");
		caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-2", childBob, "caregiver-bob", Instant.now()), "SYS");

		Jwt parentAlice = mockJwt("sub-alice", "PARENT");
		when(identityClient.getParentChildren(parentAlice.getTokenValue()))
				.thenReturn(List.of(new ChildView(childAlice, "Alice", "2020-01-01", "Mother")));

		List<CaseSummaryResponse> aliceCases = caseService.parentCases(parentAlice);
		assertThat(aliceCases).hasSize(1);
		assertThat(aliceCases.getFirst().childReference()).isEqualTo(childAlice);

		Jwt parentBob = mockJwt("sub-bob", "PARENT");
		when(identityClient.getParentChildren(parentBob.getTokenValue()))
				.thenReturn(List.of(new ChildView(childBob, "Bob", "2021-02-02", "Father")));

		List<CaseSummaryResponse> bobCases = caseService.parentCases(parentBob);
		assertThat(bobCases).hasSize(1);
		assertThat(bobCases.getFirst().childReference()).isEqualTo(childBob);
	}

	@Test
	@DisplayName("3. Cross-parent access to case details is blocked")
	void parentCannotOpenAnotherParentsCase() {
		UUID childAlice = UUID.randomUUID();
		UUID childBob = UUID.randomUUID();

		CaseRecord caseBob = caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-2", childBob, "caregiver-bob", Instant.now()), "SYS");

		Jwt parentAlice = mockJwt("sub-alice", "PARENT");
		when(identityClient.getParentChildren(parentAlice.getTokenValue()))
				.thenReturn(List.of(new ChildView(childAlice, "Alice", "2020-01-01", "Mother")));

		assertThatThrownBy(() -> caseService.caseDetail(parentAlice, caseBob.getId()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not authorized for this child's case");
	}

	@Test
	@DisplayName("4. Doctor sees assigned authorized cases and unassigned doctor is denied")
	void doctorAccessControl() {
		UUID childAlice = UUID.randomUUID();
		CaseRecord caseAlice = caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-1", childAlice, "caregiver-alice", Instant.now()), "SYS");

		Jwt doctorA = mockJwt("sub-doc-a", "DOCTOR");
		when(identityClient.getDoctorAssignedCases(doctorA.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(UUID.randomUUID(), childAlice, "CASE-REF-01", "Alice", "IN_PROGRESS", true)));

		CaseDetailResponse detail = caseService.caseDetail(doctorA, caseAlice.getId());
		assertThat(detail).isNotNull();
		assertThat(detail.id()).isEqualTo(caseAlice.getId());

		// Unassigned doctor
		Jwt doctorB = mockJwt("sub-doc-b", "DOCTOR");
		when(identityClient.getDoctorAssignedCases(doctorB.getTokenValue()))
				.thenReturn(List.of());

		assertThatThrownBy(() -> caseService.caseDetail(doctorB, caseAlice.getId()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not assigned to this case");
	}

	@Test
	@DisplayName("Doctor case list includes only cases belonging to assigned children")
	void doctorCaseListIsScopedToAssignedChildren() {
		UUID childAlice = UUID.randomUUID();
		UUID childBob = UUID.randomUUID();
		caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-A", childAlice, "caregiver-a", Instant.now()), "SYS");
		caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-B", childBob, "caregiver-b", Instant.now()), "SYS");

		Jwt doctor = mockJwt("sub-doc-scoped", "DOCTOR");
		when(identityClient.getDoctorAssignedCases(doctor.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(UUID.randomUUID(), childAlice, "CASE-A", "Alice", "IN_PROGRESS", true)));

		List<CaseSummaryResponse> visibleCases = caseService.doctorCases(doctor);
		assertThat(visibleCases).hasSize(1);
		assertThat(visibleCases.getFirst().childReference()).isEqualTo(childAlice);
		assertThat(visibleCases.getFirst().childDisplayName()).isEqualTo("Alice");
	}

	@Test
	@DisplayName("5. Admin status transitions enforce valid lifecycle rules and record history")
	void adminStatusTransitionsAndHistory() {
		UUID childAlice = UUID.randomUUID();
		CaseRecord created = caseService.createOrGetCase(new CreateCaseRequest(UUID.randomUUID(), "SUB-1", childAlice, "caregiver-alice", Instant.now()), "SYS");

		Jwt admin = mockJwt("sub-admin", "ADMIN");

		// Transition SUBMITTED -> AWAITING_ASSIGNMENT
		CaseDetailResponse step1 = caseService.adminUpdateStatus(admin, created.getId(),
				new UpdateCaseStatusRequest(CaseStatus.AWAITING_ASSIGNMENT, "Intake triage complete"));
		assertThat(step1.status()).isEqualTo(CaseStatus.AWAITING_ASSIGNMENT);

		// Transition AWAITING_ASSIGNMENT -> ASSIGNED
		CaseDetailResponse step2 = caseService.adminUpdateStatus(admin, created.getId(),
				new UpdateCaseStatusRequest(CaseStatus.ASSIGNED, "Assigned to Dr. Rao"));
		assertThat(step2.status()).isEqualTo(CaseStatus.ASSIGNED);

		// Invalid transition ASSIGNED -> REVIEW_COMPLETED directly should fail
		assertThatThrownBy(() -> caseService.adminUpdateStatus(admin, created.getId(),
				new UpdateCaseStatusRequest(CaseStatus.REVIEW_COMPLETED, "Premature completion")))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("Cannot transition case from ASSIGNED to REVIEW_COMPLETED");

		// Transition ASSIGNED -> CLOSED
		CaseDetailResponse step3 = caseService.adminUpdateStatus(admin, created.getId(),
				new UpdateCaseStatusRequest(CaseStatus.CLOSED, "Case closed administratively"));
		assertThat(step3.status()).isEqualTo(CaseStatus.CLOSED);

		// Verify status history
		List<CaseStatusHistoryItem> history = caseService.caseHistory(admin, created.getId());
		assertThat(history).hasSize(4);
		assertThat(history.get(0).newStatus()).isEqualTo(CaseStatus.SUBMITTED);
		assertThat(history.get(1).newStatus()).isEqualTo(CaseStatus.AWAITING_ASSIGNMENT);
		assertThat(history.get(2).newStatus()).isEqualTo(CaseStatus.ASSIGNED);
		assertThat(history.get(3).newStatus()).isEqualTo(CaseStatus.CLOSED);
	}
}
