package in.neurodetect.report.service;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.neurodetect.report.client.AssessmentServiceClient;
import in.neurodetect.report.client.AssessmentServiceClient.AssessmentSnapshotView;
import in.neurodetect.report.client.AssessmentServiceClient.AssessmentView;
import in.neurodetect.report.client.CaseServiceClient;
import in.neurodetect.report.client.CaseServiceClient.CaseView;
import in.neurodetect.report.client.ClinicalReviewServiceClient;
import in.neurodetect.report.client.ClinicalReviewServiceClient.ClinicalReviewView;
import in.neurodetect.report.client.IdentityAccessClient;
import in.neurodetect.report.client.IdentityAccessClient.ChildView;
import in.neurodetect.report.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.report.client.QuestionBankClient;
import in.neurodetect.report.client.QuestionBankClient.VersionedQuestionView;
import in.neurodetect.report.domain.ReportRecord;
import in.neurodetect.report.domain.ReportRepository;
import in.neurodetect.report.domain.ReportStatus;
import in.neurodetect.report.domain.ReportType;
import in.neurodetect.report.dto.ReportModels.GenerateReportRequest;
import in.neurodetect.report.dto.ReportModels.ReportSummaryResponse;
import in.neurodetect.report.exception.ApiException;
import in.neurodetect.report.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

public class ReportServiceIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private ReportService reportService;

	@Autowired
	private ReportRepository reportRepository;

	@MockitoBean
	private CaseServiceClient caseClient;

	@MockitoBean
	private AssessmentServiceClient assessmentClient;

	@MockitoBean
	private IdentityAccessClient identityClient;

	@MockitoBean
	private QuestionBankClient questionBankClient;

	@MockitoBean
	private ClinicalReviewServiceClient reviewClient;

	private final UUID caseId = UUID.randomUUID();
	private final UUID assessmentId = UUID.randomUUID();
	private final UUID childId = UUID.randomUUID();

	private final String syntheticSnapshotPayload = """
			{
			  "schemaVersion": 1,
			  "assessment": {
			    "assessmentId": "%s",
			    "participantReference": "%s",
			    "status": "SUBMITTED",
			    "ageMonths": 30,
			    "district": "Delhi",
			    "firstConcernAgeMonths": 18,
			    "presentingConcerns": ["SPEECH_DELAY"],
			    "questionnaireVersions": {"ND_CORE": 1},
			    "createdAt": "2026-11-20T10:00:00Z",
			    "submittedAt": "2026-11-20T10:20:00Z"
			  },
			  "responses": [
			    {
			      "question": {
			        "questionId": "SOC_01",
			        "questionnaireCode": "ND_CORE",
			        "questionnaireVersion": 1
			      },
			      "answerStatus": "CONFIRMED",
			      "normalizedAnswer": "YES",
			      "originalResponseText": "Always smiles when spoken to"
			    }
			  ]
			}
			""".formatted(assessmentId, childId);

	@BeforeEach
	void setUpMocks() {
		CaseView caseView = new CaseView(
				caseId,
				"CASE-SYNTHETIC-01",
				assessmentId,
				"SUBMISSION-SHA-01",
				childId,
				"parent-user-1",
				"SUBMITTED");

		Mockito.when(caseClient.getCaseById(caseId)).thenReturn(caseView);
		Mockito.when(caseClient.getCaseByAssessmentId(assessmentId)).thenReturn(caseView);

		AssessmentSnapshotView snapshotView = new AssessmentSnapshotView(
				UUID.randomUUID(),
				assessmentId,
				syntheticSnapshotPayload,
				"SUBMISSION-SHA-01",
				Instant.now());

		Mockito.when(assessmentClient.getSnapshot(assessmentId)).thenReturn(snapshotView);

		VersionedQuestionView questionView = new VersionedQuestionView(
				"ND_CORE",
				1,
				"en",
				"SOC_01",
				1,
				"Does your child smile when spoken to?",
				"SINGLE_CHOICE",
				Collections.emptyList());
		Mockito.when(questionBankClient.getQuestion(anyString(), anyInt(), anyString(), anyString()))
				.thenReturn(questionView);
	}

	private Jwt mockJwt(String sub, String role) {
		return Jwt.withTokenValue("mock-token-" + sub)
				.header("alg", "none")
				.claim("sub", sub)
				.claim("preferred_username", sub)
				.claim("email", sub + "@example.com")
				.claim("realm_access", Map.of("roles", List.of(role)))
				.build();
	}

	@Test
	void requestReportGenerationGeneratesAndStoresReportSuccessfully() {
		Jwt parentJwt = mockJwt("parent-user-1", "PARENT");
		Mockito.when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childId, "Synthetic Child", "2024-05-01", "MOTHER")));

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");
		ReportSummaryResponse summary = reportService.requestReportGeneration(parentJwt, request);

		assertThat(summary).isNotNull();
		assertThat(summary.status()).isEqualTo(ReportStatus.AVAILABLE);
		assertThat(summary.caseReference()).isEqualTo("CASE-SYNTHETIC-01");
		assertThat(summary.reportType()).isEqualTo(ReportType.UNREVIEWED_ASSESSMENT_SUMMARY);
		assertThat(summary.reportVersion()).isEqualTo(1);
		assertThat(summary.fileSizeBytes()).isGreaterThan(0);
	}

	@Test
	void idempotentGenerationReturnsSameReportWithoutDuplication() {
		Jwt parentJwt = mockJwt("parent-user-1", "PARENT");
		Mockito.when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childId, "Synthetic Child", "2024-05-01", "MOTHER")));

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");

		ReportSummaryResponse first = reportService.requestReportGeneration(parentJwt, request);
		ReportSummaryResponse second = reportService.requestReportGeneration(parentJwt, request);

		assertThat(first.id()).isEqualTo(second.id());
		assertThat(first.reportReference()).isEqualTo(second.reportReference());

		// Verify database has exactly 1 row
		List<ReportRecord> list = reportRepository.findByCaseIdOrderByCreatedAtDesc(caseId);
		assertThat(list).hasSize(1);
	}

	@Test
	void parentDeniedForOtherChild() {
		Jwt parentJwt = mockJwt("parent-intruder", "PARENT");
		UUID otherChildId = UUID.randomUUID();
		Mockito.when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(otherChildId, "Other Child", "2024-01-01", "FATHER")));

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");

		assertThatThrownBy(() -> reportService.requestReportGeneration(parentJwt, request))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void doctorCanGenerateReportForAssignedCase() {
		Jwt doctorJwt = mockJwt("doctor-user-1", "DOCTOR");
		Mockito.when(identityClient.getDoctorAssignedCases(doctorJwt.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(caseId, childId, "CASE-SYNTHETIC-01", "Child", "IN_REVIEW", true)));

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");
		ReportSummaryResponse summary = reportService.requestReportGeneration(doctorJwt, request);

		assertThat(summary).isNotNull();
		assertThat(summary.status()).isEqualTo(ReportStatus.AVAILABLE);
	}

	@Test
	void doctorDeniedForUnassignedCase() {
		Jwt doctorJwt = mockJwt("doctor-unassigned", "DOCTOR");
		Mockito.when(identityClient.getDoctorAssignedCases(doctorJwt.getTokenValue()))
				.thenReturn(Collections.emptyList());

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");

		assertThatThrownBy(() -> reportService.requestReportGeneration(doctorJwt, request))
				.isInstanceOf(AccessDeniedException.class);
	}

	@Test
	void adminCannotDownloadPrivateReport() {
		// First generate report as parent
		Jwt parentJwt = mockJwt("parent-user-1", "PARENT");
		Mockito.when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childId, "Synthetic Child", "2024-05-01", "MOTHER")));

		GenerateReportRequest request = new GenerateReportRequest(caseId, assessmentId, ReportType.UNREVIEWED_ASSESSMENT_SUMMARY, "en");
		ReportSummaryResponse summary = reportService.requestReportGeneration(parentJwt, request);

		// Admin attempts download
		Jwt adminJwt = mockJwt("admin-user-1", "ADMIN");

		assertThatThrownBy(() -> reportService.downloadReport(adminJwt, summary.id()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("Administrators do not have authorization to download private clinical assessment reports");

		// Parent downloads successfully
		Resource res = reportService.downloadReport(parentJwt, summary.id());
		assertThat(res).isNotNull();
		assertThat(res.exists()).isTrue();
	}

	@Test
	void clinicianReviewedReport_failsIfReviewNotApproved() {
		Jwt doctorJwt = mockJwt("doctor-user-1", "DOCTOR");
		Mockito.when(identityClient.getDoctorAssignedCases(doctorJwt.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(caseId, childId, "CASE-SYNTHETIC-01", "Child", "IN_REVIEW", true)));

		// Review is still in progress
		ClinicalReviewView review = new ClinicalReviewView(
				UUID.randomUUID(), caseId, assessmentId, "doctor-user-1", "IN_PROGRESS", 0L,
				Instant.now(), Instant.now(), null, null, null, null, "Draft");
		Mockito.when(reviewClient.getReviewByCase(caseId)).thenReturn(review);

		GenerateReportRequest req = new GenerateReportRequest(caseId, assessmentId, ReportType.CLINICIAN_REVIEWED_REPORT, "en");
		assertThatThrownBy(() -> reportService.requestReportGeneration(doctorJwt, req))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("clinical review is approved");
	}

	@Test
	void clinicianReviewedReport_succeedsWhenApproved_andRestrictedUntilReleased() {
		Jwt doctorJwt = mockJwt("doctor-user-1", "DOCTOR");
		Mockito.when(identityClient.getDoctorAssignedCases(doctorJwt.getTokenValue()))
				.thenReturn(List.of(new DoctorCaseItem(caseId, childId, "CASE-SYNTHETIC-01", "Child", "IN_REVIEW", true)));

		Jwt parentJwt = mockJwt("parent-user-1", "PARENT");
		Mockito.when(identityClient.getParentChildren(parentJwt.getTokenValue()))
				.thenReturn(List.of(new ChildView(childId, "Synthetic Child", "2024-05-01", "MOTHER")));

		// Approved review
		ClinicalReviewView approvedReview = new ClinicalReviewView(
				UUID.randomUUID(), caseId, assessmentId, "doctor-user-1", "APPROVED", 1L,
				Instant.now(), Instant.now(), Instant.now(), "doctor-user-1", null, null, "Verified clinical observations.");
		Mockito.when(reviewClient.getReviewByCase(caseId)).thenReturn(approvedReview);

		GenerateReportRequest req = new GenerateReportRequest(caseId, assessmentId, ReportType.CLINICIAN_REVIEWED_REPORT, "en");
		ReportSummaryResponse summary = reportService.requestReportGeneration(doctorJwt, req);

		assertThat(summary.reportType()).isEqualTo(ReportType.CLINICIAN_REVIEWED_REPORT);
		assertThat(summary.status()).isEqualTo(ReportStatus.AVAILABLE);

		// Parent cannot download yet (not released)
		assertThatThrownBy(() -> reportService.downloadReport(parentJwt, summary.id()))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("not yet been released");

		// Doctor can download approved report
		Resource docRes = reportService.downloadReport(doctorJwt, summary.id());
		assertThat(docRes).isNotNull();
		assertThat(docRes.exists()).isTrue();

		// Once released, parent can download
		ClinicalReviewView releasedReview = new ClinicalReviewView(
				approvedReview.id(), caseId, assessmentId, "doctor-user-1", "RELEASED", 2L,
				Instant.now(), Instant.now(), approvedReview.approvedAt(), "doctor-user-1", Instant.now(), "doctor-user-1", "Verified clinical observations.");
		Mockito.when(reviewClient.getReviewByCase(caseId)).thenReturn(releasedReview);

		Resource parentRes = reportService.downloadReport(parentJwt, summary.id());
		assertThat(parentRes).isNotNull();
		assertThat(parentRes.exists()).isTrue();
	}
}
