package in.neurodetect.review.service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.review.client.AssessmentServiceClient;
import in.neurodetect.review.client.AssessmentServiceClient.AssessmentView;
import in.neurodetect.review.client.CaseServiceClient;
import in.neurodetect.review.client.CaseServiceClient.CaseView;
import in.neurodetect.review.client.IdentityAccessClient;
import in.neurodetect.review.client.IdentityAccessClient.ChildView;
import in.neurodetect.review.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.review.client.IdentityAccessClient.UserProfileView;
import in.neurodetect.review.client.ReportServiceClient;
import in.neurodetect.review.domain.ClinicalReviewRecord;
import in.neurodetect.review.domain.ClinicalReviewRepository;
import in.neurodetect.review.domain.ReviewStatus;
import in.neurodetect.review.dto.ReviewModels.ApproveReviewRequest;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewDetailResponse;
import in.neurodetect.review.dto.ReviewModels.ReleaseReviewRequest;
import in.neurodetect.review.dto.ReviewModels.RequestInformationRequest;
import in.neurodetect.review.dto.ReviewModels.ReturnReviewRequest;
import in.neurodetect.review.dto.ReviewModels.SaveNotesRequest;
import in.neurodetect.review.dto.ReviewModels.StartReviewRequest;
import in.neurodetect.review.dto.ReviewModels.SubmitReviewRequest;
import in.neurodetect.review.exception.ApiException;
import in.neurodetect.review.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

public class ClinicalReviewServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private ClinicalReviewService reviewService;

	@Autowired
	private ClinicalReviewRepository reviewRepository;

	@MockitoBean
	private CaseServiceClient caseClient;

	@MockitoBean
	private IdentityAccessClient identityClient;

	@MockitoBean
	private AssessmentServiceClient assessmentClient;

	@MockitoBean
	private ReportServiceClient reportClient;

	private final UUID caseId = UUID.randomUUID();
	private final UUID assessmentId = UUID.randomUUID();
	private final UUID childId = UUID.randomUUID();
	private final String doctorSub = "doctor-sub-001";
	private final String parentSub = "parent-sub-002";
	private final String adminSub = "admin-sub-003";

	@BeforeEach
	void setUpMocks() {
		CaseView caseView = new CaseView(
				caseId,
				"CASE-SYNTHETIC-01",
				assessmentId,
				"SUB-01",
				childId,
				parentSub,
				"ASSIGNED");

		Mockito.when(caseClient.getCaseById(caseId)).thenReturn(caseView);

		UserProfileView doctorProfile = new UserProfileView(
				"user-001",
				doctorSub,
				"dr.smith@example.com",
				"Dr. Smith",
				"DOCTOR",
				"APPROVED",
				true);

		Mockito.when(identityClient.getCurrentProfile(anyString())).thenReturn(doctorProfile);

		DoctorCaseItem assignedCase = new DoctorCaseItem(caseId, childId, "CASE-SYNTHETIC-01", "Synthetic Child", "PENDING", true);
		Mockito.when(identityClient.getDoctorAssignedCases(anyString())).thenReturn(List.of(assignedCase));

		ChildView childView = new ChildView(childId, "Synthetic Child", "2023-01-01", "MOTHER");
		Mockito.when(identityClient.getParentChildren(anyString())).thenReturn(List.of(childView));
	}

	private Jwt doctorJwt() {
		return Jwt.withTokenValue("mock-doctor-token")
				.header("alg", "none")
				.claim("sub", doctorSub)
				.claim("preferred_username", "doctor_smith")
				.claim("email", "dr.smith@example.com")
				.claim("realm_access", Map.of("roles", List.of("DOCTOR")))
				.build();
	}

	private Jwt parentJwt() {
		return Jwt.withTokenValue("mock-parent-token")
				.header("alg", "none")
				.claim("sub", parentSub)
				.claim("preferred_username", "parent_jane")
				.claim("email", "parent.jane@example.com")
				.claim("realm_access", Map.of("roles", List.of("PARENT")))
				.build();
	}

	private Jwt adminJwt() {
		return Jwt.withTokenValue("mock-admin-token")
				.header("alg", "none")
				.claim("sub", adminSub)
				.claim("preferred_username", "admin_ops")
				.claim("email", "admin.ops@example.com")
				.claim("realm_access", Map.of("roles", List.of("ADMIN")))
				.build();
	}

	@Test
	void startReview_byAssignedVerifiedDoctor_succeedsAndReturnsInProgress() {
		ClinicalReviewDetailResponse detail = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));

		assertThat(detail).isNotNull();
		assertThat(detail.caseId()).isEqualTo(caseId);
		assertThat(detail.assessmentId()).isEqualTo(assessmentId);
		assertThat(detail.doctorReference()).isEqualTo(doctorSub);
		assertThat(detail.reviewStatus()).isEqualTo(ReviewStatus.IN_PROGRESS);
		assertThat(detail.version()).isEqualTo(0L);

		// Idempotent: starting again returns the existing review
		ClinicalReviewDetailResponse again = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));
		assertThat(again.id()).isEqualTo(detail.id());
	}

	@Test
	void startReview_byUnassignedDoctor_isDenied() {
		Mockito.when(identityClient.getDoctorAssignedCases(anyString())).thenReturn(Collections.emptyList());

		assertThatThrownBy(() -> reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId)))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not assigned");
	}

	@Test
	void saveNotes_andOptimisticLocking() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));

		SaveNotesRequest save1 = new SaveNotesRequest("Initial observation: caregiver responses consistent.", initial.version());
		ClinicalReviewDetailResponse updated1 = reviewService.saveNotes(doctorJwt(), initial.id(), save1);

		assertThat(updated1.currentNoteText()).isEqualTo("Initial observation: caregiver responses consistent.");

		// Calling with stale expectedVersion triggers optimistic locking exception
		SaveNotesRequest stale = new SaveNotesRequest("Stale note text", 999L);
		assertThatThrownBy(() -> reviewService.saveNotes(doctorJwt(), initial.id(), stale))
				.isInstanceOf(ObjectOptimisticLockingFailureException.class);
	}

	@Test
	void requestInformation_transitionsStatus() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));

		RequestInformationRequest req = new RequestInformationRequest(
				"Clarification required on language milestones",
				List.of("Has the child used two-word phrases regularly?"),
				initial.version());

		ClinicalReviewDetailResponse updated = reviewService.requestInformation(doctorJwt(), initial.id(), req);

		assertThat(updated.reviewStatus()).isEqualTo(ReviewStatus.INFORMATION_REQUESTED);
		assertThat(updated.history()).isNotEmpty();
	}

	@Test
	void submitReview_withoutNotesFails_withNotesTransitionsToReadyForApproval() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));

		SubmitReviewRequest submitReq = new SubmitReviewRequest(initial.version());
		assertThatThrownBy(() -> reviewService.submitReview(doctorJwt(), initial.id(), submitReq))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("notes cannot be empty");

		// Add note
		reviewService.saveNotes(doctorJwt(), initial.id(), new SaveNotesRequest("Detailed clinical evaluation.", initial.version()));

		ClinicalReviewRecord record = reviewRepository.findById(initial.id()).orElseThrow();
		ClinicalReviewDetailResponse submitted = reviewService.submitReview(doctorJwt(), initial.id(), new SubmitReviewRequest(record.getVersion()));

		assertThat(submitted.reviewStatus()).isEqualTo(ReviewStatus.READY_FOR_APPROVAL);
	}

	@Test
	void approveReview_byAdminIsDenied_byDoctorSucceedsAndTriggersReport() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));
		reviewService.saveNotes(doctorJwt(), initial.id(), new SaveNotesRequest("Clinical findings documented.", initial.version()));
		ClinicalReviewRecord record1 = reviewRepository.findById(initial.id()).orElseThrow();
		reviewService.submitReview(doctorJwt(), initial.id(), new SubmitReviewRequest(record1.getVersion()));

		ClinicalReviewRecord record2 = reviewRepository.findById(initial.id()).orElseThrow();

		// Admin cannot approve
		assertThatThrownBy(() -> reviewService.approveReview(adminJwt(), initial.id(), new ApproveReviewRequest("Admin approval", record2.getVersion())))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Only verified clinicians can approve clinical reviews");

		// Doctor approves
		ClinicalReviewDetailResponse approved = reviewService.approveReview(doctorJwt(), initial.id(), new ApproveReviewRequest("Screening verified.", record2.getVersion()));

		assertThat(approved.reviewStatus()).isEqualTo(ReviewStatus.APPROVED);
		assertThat(approved.approvedBy()).isEqualTo(doctorSub);
		assertThat(approved.approvedAt()).isNotNull();

		Mockito.verify(reportClient).triggerReviewedReportGeneration(anyString(), eq(caseId), eq(assessmentId));
	}

	@Test
	void returnReview_transitionsToReturnedForRevision() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));
		reviewService.saveNotes(doctorJwt(), initial.id(), new SaveNotesRequest("Notes to review.", initial.version()));
		ClinicalReviewRecord record1 = reviewRepository.findById(initial.id()).orElseThrow();
		reviewService.submitReview(doctorJwt(), initial.id(), new SubmitReviewRequest(record1.getVersion()));

		ClinicalReviewRecord record2 = reviewRepository.findById(initial.id()).orElseThrow();
		ClinicalReviewDetailResponse returned = reviewService.returnReview(doctorJwt(), initial.id(), new ReturnReviewRequest("Needs further intake verification.", record2.getVersion()));

		assertThat(returned.reviewStatus()).isEqualTo(ReviewStatus.RETURNED_FOR_REVISION);
	}

	@Test
	void releaseReview_transitionsToReleasedAndAllowsParentToView() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));
		reviewService.saveNotes(doctorJwt(), initial.id(), new SaveNotesRequest("Clinical observation notes.", initial.version()));
		ClinicalReviewRecord record1 = reviewRepository.findById(initial.id()).orElseThrow();
		reviewService.submitReview(doctorJwt(), initial.id(), new SubmitReviewRequest(record1.getVersion()));

		ClinicalReviewRecord record2 = reviewRepository.findById(initial.id()).orElseThrow();
		reviewService.approveReview(doctorJwt(), initial.id(), new ApproveReviewRequest("Approved", record2.getVersion()));

		ClinicalReviewRecord record3 = reviewRepository.findById(initial.id()).orElseThrow();
		ClinicalReviewDetailResponse released = reviewService.releaseReview(doctorJwt(), initial.id(), new ReleaseReviewRequest(record3.getVersion()));

		assertThat(released.reviewStatus()).isEqualTo(ReviewStatus.RELEASED);
		assertThat(released.releasedBy()).isEqualTo(doctorSub);
		assertThat(released.releasedAt()).isNotNull();

		// Parent views released review
		ClinicalReviewDetailResponse parentView = reviewService.getReview(parentJwt(), initial.id());
		assertThat(parentView.reviewStatus()).isEqualTo(ReviewStatus.RELEASED);
		assertThat(parentView.currentNoteText()).isEqualTo("Clinical observation notes.");
	}

	@Test
	void parentCannotViewUnreleasedDraftNotes() {
		ClinicalReviewDetailResponse initial = reviewService.startReview(doctorJwt(), new StartReviewRequest(caseId));
		reviewService.saveNotes(doctorJwt(), initial.id(), new SaveNotesRequest("Confidential clinician draft.", initial.version()));

		ClinicalReviewDetailResponse parentView = reviewService.getReview(parentJwt(), initial.id());
		assertThat(parentView.reviewStatus()).isEqualTo(ReviewStatus.IN_PROGRESS);
		assertThat(parentView.currentNoteText()).isNull(); // Redacted prior to release
	}
}
