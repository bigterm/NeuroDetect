package in.neurodetect.report.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import in.neurodetect.report.generator.PdfReportGenerator;
import in.neurodetect.report.generator.PdfReportGenerator.QuestionAnswerItem;
import in.neurodetect.report.generator.PdfReportGenerator.ReportGenerationData;
import in.neurodetect.report.storage.ReportStorageService;
import in.neurodetect.report.storage.ReportStorageService.StorageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReportService {

	private static final Logger log = LoggerFactory.getLogger(ReportService.class);

	private final ReportRepository reportRepository;
	private final ReportStorageService storageService;
	private final PdfReportGenerator pdfGenerator;
	private final CaseServiceClient caseClient;
	private final AssessmentServiceClient assessmentClient;
	private final IdentityAccessClient identityClient;
	private final QuestionBankClient questionBankClient;
	private final ClinicalReviewServiceClient reviewClient;
	private final ObjectMapper objectMapper;

	public ReportService(
			ReportRepository reportRepository,
			ReportStorageService storageService,
			PdfReportGenerator pdfGenerator,
			CaseServiceClient caseClient,
			AssessmentServiceClient assessmentClient,
			IdentityAccessClient identityClient,
			QuestionBankClient questionBankClient,
			ClinicalReviewServiceClient reviewClient,
			ObjectMapper objectMapper) {
		this.reportRepository = reportRepository;
		this.storageService = storageService;
		this.pdfGenerator = pdfGenerator;
		this.caseClient = caseClient;
		this.assessmentClient = assessmentClient;
		this.identityClient = identityClient;
		this.questionBankClient = questionBankClient;
		this.reviewClient = reviewClient;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public ReportSummaryResponse requestReportGeneration(Jwt jwt, GenerateReportRequest request) {
		String role = applicationRole(jwt);

		// 1. Resolve Case and Assessment references
		CaseView caseView = null;
		UUID caseId = request.caseId();
		UUID assessmentId = request.assessmentId();

		if (caseId != null) {
			caseView = caseClient.getCaseById(caseId);
		}
		if (caseView == null && assessmentId != null) {
			caseView = caseClient.getCaseByAssessmentId(assessmentId);
		}
		if (caseView == null) {
			throw new ApiException("CASE_NOT_FOUND", "Could not find registered case record.", HttpStatus.NOT_FOUND);
		}

		if (assessmentId == null) {
			assessmentId = caseView.assessmentId();
		}

		// 2. Authorize caller ownership/assignment
		verifyCallerCaseAccess(jwt, role, caseView, false);

		ReportType targetType = request.reportType() != null ? request.reportType() : ReportType.UNREVIEWED_ASSESSMENT_SUMMARY;

		if (targetType == ReportType.CLINICIAN_REVIEWED_REPORT) {
			ClinicalReviewView review = reviewClient.getReviewByCase(caseView.id());
			if (review == null || (!"APPROVED".equals(review.reviewStatus()) && !"RELEASED".equals(review.reviewStatus()))) {
				throw new ApiException("REVIEW_NOT_APPROVED",
						"A clinician-reviewed report can only be generated after clinical review is approved.", HttpStatus.CONFLICT);
			}
		}

		// 3. Check Idempotency for (assessmentId, targetType, 1)
		Optional<ReportRecord> existing = reportRepository.findByAssessmentIdAndReportTypeAndReportVersion(
				assessmentId, targetType, 1);
		if (existing.isPresent()) {
			ReportRecord report = existing.get();
			if (report.getStatus() == ReportStatus.AVAILABLE) {
				log.info("Idempotent report request for assessment {}: returning existing report {}", assessmentId, report.getReportReference());
				return toSummary(report);
			}
			if (report.getStatus() == ReportStatus.GENERATING) {
				return toSummary(report);
			}
		}

		// 4. Verify assessment is submitted & retrieve immutable snapshot
		AssessmentSnapshotView snapshotView = assessmentClient.getSnapshot(assessmentId);
		if (snapshotView == null || snapshotView.snapshotPayload() == null) {
			throw new ApiException("SNAPSHOT_NOT_FOUND", "No immutable snapshot found for this assessment. Only submitted assessments can generate reports.", HttpStatus.BAD_REQUEST);
		}

		// 5. Build or reuse ReportRecord
		ReportRecord report;
		Instant now = Instant.now();
		if (existing.isPresent()) {
			report = existing.get();
			report.setStatus(ReportStatus.GENERATING);
			report.setUpdatedAt(now);
			report.setErrorMessage(null);
		} else {
			UUID reportId = UUID.randomUUID();
			String reportRef = "REP-" + reportId.toString().substring(0, 8).toUpperCase();
			report = new ReportRecord(
					reportId,
					reportRef,
					caseView.id(),
					caseView.caseReference(),
					assessmentId,
					caseView.submissionReference(),
					targetType,
					1,
					ReportStatus.GENERATING,
					now,
					now);
		}
		reportRepository.saveAndFlush(report);

		// 6. Parse snapshot and generate PDF
		try {
			ReportGenerationData genData = buildGenerationData(report, caseView, snapshotView, request.language());
			byte[] pdfBytes = pdfGenerator.generatePdf(genData);

			StorageResult stored = storageService.store(report.getId(), pdfBytes);

			report.setStatus(ReportStatus.AVAILABLE);
			report.setStorageReference(stored.storageReference());
			report.setFileChecksum(stored.fileChecksum());
			report.setFileSizeBytes(stored.fileSizeBytes());
			report.setGeneratedAt(Instant.now());
			report.setUpdatedAt(Instant.now());
			reportRepository.save(report);

			log.info("Successfully generated report {} for case {}", report.getReportReference(), caseView.caseReference());
			return toSummary(report);
		} catch (Exception ex) {
			log.error("Failed to generate report {}: ", report.getReportReference(), ex);
			report.setStatus(ReportStatus.FAILED);
			report.setErrorMessage(ex.getMessage());
			report.setUpdatedAt(Instant.now());
			reportRepository.save(report);
			throw new ApiException("GENERATION_FAILED", "Failed to generate assessment summary report: " + ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@Transactional(readOnly = true)
	public ReportSummaryResponse getReport(Jwt jwt, UUID reportId) {
		ReportRecord report = reportRepository.findById(reportId)
				.orElseThrow(() -> new ApiException("REPORT_NOT_FOUND", "The requested report was not found.", HttpStatus.NOT_FOUND));

		String role = applicationRole(jwt);
		CaseView caseView = caseClient.getCaseById(report.getCaseId());
		if (caseView != null) {
			verifyCallerCaseAccess(jwt, role, caseView, false);
		}

		return toSummary(report);
	}

	@Transactional(readOnly = true)
	public List<ReportSummaryResponse> listAdminReports() {
		return reportRepository.findTop100ByOrderByCreatedAtDesc().stream()
				.map(this::toSummary)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<ReportSummaryResponse> getCaseReports(Jwt jwt, UUID caseId) {
		CaseView caseView = caseClient.getCaseById(caseId);
		if (caseView == null) {
			throw new ApiException("CASE_NOT_FOUND", "Case not found.", HttpStatus.NOT_FOUND);
		}

		String role = applicationRole(jwt);
		verifyCallerCaseAccess(jwt, role, caseView, false);

		return reportRepository.findByCaseIdOrderByCreatedAtDesc(caseId).stream()
				.map(this::toSummary)
				.toList();
	}

	@Transactional(readOnly = true)
	public Resource downloadReport(Jwt jwt, UUID reportId) {
		ReportRecord report = reportRepository.findById(reportId)
				.orElseThrow(() -> new ApiException("REPORT_NOT_FOUND", "The requested report was not found.", HttpStatus.NOT_FOUND));

		if (report.getStatus() != ReportStatus.AVAILABLE || report.getStorageReference() == null) {
			throw new ApiException("REPORT_NOT_AVAILABLE", "Report PDF has not been generated or is unavailable.", HttpStatus.BAD_REQUEST);
		}

		String role = applicationRole(jwt);
		// Security requirement: Administrator cannot view/download private child clinical report content
		if ("ADMIN".equals(role)) {
			throw new AccessDeniedException("Administrators do not have authorization to download private clinical assessment reports.");
		}

		CaseView caseView = caseClient.getCaseById(report.getCaseId());
		if (caseView == null) {
			throw new ApiException("CASE_NOT_FOUND", "Case record missing.", HttpStatus.NOT_FOUND);
		}

		verifyCallerCaseAccess(jwt, role, caseView, true);

		// If report is CLINICIAN_REVIEWED_REPORT and caller is PARENT, verify that review is RELEASED
		if (report.getReportType() == ReportType.CLINICIAN_REVIEWED_REPORT && "PARENT".equals(role)) {
			ClinicalReviewView review = reviewClient.getReviewByCase(report.getCaseId());
			if (review == null || !"RELEASED".equals(review.reviewStatus())) {
				throw new AccessDeniedException("Clinician-reviewed report has not yet been released to the caregiver.");
			}
		}

		return storageService.loadAsResource(report.getStorageReference());
	}

	@Transactional
	public ReportSummaryResponse retryReport(Jwt jwt, UUID reportId) {
		String role = applicationRole(jwt);
		if (!"ADMIN".equals(role)) {
			throw new AccessDeniedException("Only administrators can retry failed report generations.");
		}

		ReportRecord report = reportRepository.findById(reportId)
				.orElseThrow(() -> new ApiException("REPORT_NOT_FOUND", "Report not found.", HttpStatus.NOT_FOUND));

		CaseView caseView = caseClient.getCaseById(report.getCaseId());
		if (caseView == null) {
			throw new ApiException("CASE_NOT_FOUND", "Case record missing.", HttpStatus.NOT_FOUND);
		}

		AssessmentSnapshotView snapshotView = assessmentClient.getSnapshot(report.getAssessmentId());
		if (snapshotView == null || snapshotView.snapshotPayload() == null) {
			throw new ApiException("SNAPSHOT_NOT_FOUND", "Assessment snapshot missing.", HttpStatus.BAD_REQUEST);
		}

		try {
			report.setStatus(ReportStatus.GENERATING);
			report.setErrorMessage(null);
			report.setUpdatedAt(Instant.now());
			reportRepository.saveAndFlush(report);

			ReportGenerationData genData = buildGenerationData(report, caseView, snapshotView, "en");
			byte[] pdfBytes = pdfGenerator.generatePdf(genData);

			StorageResult stored = storageService.store(report.getId(), pdfBytes);

			report.setStatus(ReportStatus.AVAILABLE);
			report.setStorageReference(stored.storageReference());
			report.setFileChecksum(stored.fileChecksum());
			report.setFileSizeBytes(stored.fileSizeBytes());
			report.setGeneratedAt(Instant.now());
			report.setUpdatedAt(Instant.now());
			reportRepository.save(report);

			return toSummary(report);
		} catch (Exception ex) {
			report.setStatus(ReportStatus.FAILED);
			report.setErrorMessage(ex.getMessage());
			report.setUpdatedAt(Instant.now());
			reportRepository.save(report);
			throw new ApiException("RETRY_FAILED", "Report generation retry failed: " + ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	private ReportGenerationData buildGenerationData(
			ReportRecord report,
			CaseView caseView,
			AssessmentSnapshotView snapshotView,
			String requestedLanguage) {
		try {
			JsonNode root = objectMapper.readTree(snapshotView.snapshotPayload());
			JsonNode asmNode = root.path("assessment");

			Integer ageMonths = asmNode.path("ageMonths").isMissingNode() || asmNode.path("ageMonths").isNull() ? null : asmNode.path("ageMonths").asInt();
			String district = asmNode.path("district").asText(null);
			Integer firstConcernAgeMonths = asmNode.path("firstConcernAgeMonths").isMissingNode() || asmNode.path("firstConcernAgeMonths").isNull() ? null : asmNode.path("firstConcernAgeMonths").asInt();

			List<String> presentingConcerns = new ArrayList<>();
			JsonNode concernsNode = asmNode.path("presentingConcerns");
			if (concernsNode.isArray()) {
				concernsNode.forEach(c -> presentingConcerns.add(c.asText()));
			}

			Map<String, Integer> questionnaireVersions = new LinkedHashMap<>();
			JsonNode qvNode = asmNode.path("questionnaireVersions");
			if (qvNode.isObject()) {
				qvNode.properties().forEach(entry -> questionnaireVersions.put(entry.getKey(), entry.getValue().asInt()));
			}

			Instant asmCreated = asmNode.path("createdAt").asText(null) != null ? Instant.parse(asmNode.path("createdAt").asText()) : report.getCreatedAt();
			Instant asmSubmitted = asmNode.path("submittedAt").asText(null) != null ? Instant.parse(asmNode.path("submittedAt").asText()) : Instant.now();

			// Parse responses
			List<QuestionAnswerItem> items = new ArrayList<>();
			JsonNode responsesNode = root.path("responses");
			if (responsesNode.isArray()) {
				for (JsonNode respNode : responsesNode) {
					JsonNode qNode = respNode.path("question");
					String qId = qNode.path("questionId").asText("");
					String qCode = qNode.path("questionnaireCode").asText("");
					int qVer = qNode.path("questionnaireVersion").asInt(1);

					String answerStatus = respNode.path("answerStatus").asText("RECORDED");
					String normalizedAnswer = respNode.path("normalizedAnswer").asText(null);
					String originalResponseText = respNode.path("originalResponseText").asText(null);

					// Retrieve pinned question wording & friendly answer label in displayed language
					String lang = requestedLanguage != null && !requestedLanguage.isBlank() ? requestedLanguage : "en";
					String promptText = null;
					VersionedQuestionView vq = questionBankClient.getQuestion(qCode, qVer, qId, lang);
					if ((vq == null || vq.text() == null) && !"en".equalsIgnoreCase(lang)) {
						// Fallback to English if requested translation not published
						vq = questionBankClient.getQuestion(qCode, qVer, qId, "en");
					}
					if (vq != null && vq.text() != null) {
						promptText = vq.text();
					}
					String displayAnswer = normalizedAnswer;
					if (vq != null && vq.options() != null && normalizedAnswer != null) {
						for (var opt : vq.options()) {
							if (opt.code() != null && opt.code().equalsIgnoreCase(normalizedAnswer) && opt.label() != null) {
								displayAnswer = opt.label();
								break;
							}
						}
					}

					items.add(new QuestionAnswerItem(
							qId,
							qCode,
							qVer,
							promptText,
							answerStatus,
							displayAnswer,
							originalResponseText));
				}
			}

			String childDisplayName = "Child " + (caseView.childReference() != null ? caseView.childReference().toString().substring(0, 8).toUpperCase() : "");

			String docRef = null;
			Instant approvedAt = null;
			Instant releasedAt = null;
			String notes = null;
			String doctorVerdict = null;
			String doctorVerifiedCategory = null;

			if (report.getReportType() == ReportType.CLINICIAN_REVIEWED_REPORT) {
				ClinicalReviewView review = reviewClient.getReviewByCase(caseView.id());
				if (review != null) {
					docRef = review.doctorReference();
					approvedAt = review.approvedAt();
					releasedAt = review.releasedAt();
					notes = review.currentNoteText();
					doctorVerdict = review.doctorVerdict();
					doctorVerifiedCategory = review.doctorVerifiedCategory();
				}
			}

			// Extract AI prediction & 0-10 category ratings from immutable snapshot (available for BOTH unreviewed & reviewed PDFs)
			JsonNode aiNode = root.path("aiPrediction");
			String aiPredictedCategory = null;
			Double aiConfidence = null;
			String aiModelVersion = null;
			String aiRationale = null;
			Double asdRating = null;
			Double adhdRating = null;
			Double asdAdhdRating = null;
			Double normalRating = null;
			List<String> redFlagQuestionIds = new ArrayList<>();
			List<String> topTriggerQuestionIds = new ArrayList<>();

			if (!aiNode.isMissingNode() && !aiNode.isNull()) {
				aiPredictedCategory = aiNode.path("predictedCategory").asText(null);
				if (aiNode.has("confidence") && !aiNode.path("confidence").isNull()) {
					aiConfidence = aiNode.path("confidence").asDouble();
				}
				aiModelVersion = aiNode.path("servedByModelTag").asText(null);
				aiRationale = aiNode.path("rationale").asText(null);
				if (aiNode.has("asdRating") && !aiNode.path("asdRating").isNull()) {
					asdRating = aiNode.path("asdRating").asDouble();
				}
				if (aiNode.has("adhdRating") && !aiNode.path("adhdRating").isNull()) {
					adhdRating = aiNode.path("adhdRating").asDouble();
				}
				if (aiNode.has("asdAdhdRating") && !aiNode.path("asdAdhdRating").isNull()) {
					asdAdhdRating = aiNode.path("asdAdhdRating").asDouble();
				}
				if (aiNode.has("normalRating") && !aiNode.path("normalRating").isNull()) {
					normalRating = aiNode.path("normalRating").asDouble();
				}
				if (aiNode.path("redFlagQuestionIds").isArray()) {
					aiNode.path("redFlagQuestionIds").forEach(n -> redFlagQuestionIds.add(n.asText()));
				}
				if (aiNode.path("topTriggerQuestionIds").isArray()) {
					aiNode.path("topTriggerQuestionIds").forEach(n -> topTriggerQuestionIds.add(n.asText()));
				}
			}

			return new ReportGenerationData(
					report.getReportReference(),
					caseView.caseReference(),
					report.getAssessmentId(),
					report.getSubmissionReference(),
					childDisplayName,
					ageMonths,
					district,
					firstConcernAgeMonths,
					presentingConcerns,
					questionnaireVersions,
					asmCreated,
					asmSubmitted,
					Instant.now(),
					requestedLanguage != null ? requestedLanguage : "en",
					items,
					report.getReportType(),
					docRef,
					approvedAt,
					releasedAt,
					notes,
					aiPredictedCategory,
					aiConfidence,
					aiModelVersion,
					aiRationale,
					asdRating,
					adhdRating,
					asdAdhdRating,
					normalRating,
					doctorVerdict,
					doctorVerifiedCategory,
					redFlagQuestionIds,
					topTriggerQuestionIds,
					List.of());
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to parse immutable assessment snapshot: " + ex.getMessage(), ex);
		}
	}

	private void verifyCallerCaseAccess(Jwt jwt, String role, CaseView caseView, boolean isDownload) {
		if ("ADMIN".equals(role)) {
			if (isDownload) {
				throw new AccessDeniedException("Administrators do not have authorization to download private clinical assessment reports.");
			}
			return;
		}

		if ("PARENT".equals(role)) {
			List<ChildView> children = identityClient.getParentChildren(jwt.getTokenValue());
			boolean ownsChild = children.stream().anyMatch(c -> c.id().equals(caseView.childReference()));
			if (!ownsChild) {
				throw new AccessDeniedException("Access denied: You are not authorized for this child's assessment report.");
			}
			return;
		}

		if ("DOCTOR".equals(role)) {
			List<DoctorCaseItem> assigned = identityClient.getDoctorAssignedCases(jwt.getTokenValue());
			boolean isAssigned = assigned.stream().anyMatch(c ->
					c.childId() != null
							&& c.childId().equals(caseView.childReference())
							&& c.consentActive());
			if (!isAssigned) {
				throw new AccessDeniedException("Access denied: You do not have an active assignment or consent for this case.");
			}
			return;
		}

		throw new AccessDeniedException("Access denied: Unauthorized role.");
	}

	private String applicationRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (realmAccess instanceof Map<?, ?> map) {
			Object rolesObj = map.get("roles");
			if (rolesObj instanceof List<?> roles) {
				if (roles.contains("ADMIN")) return "ADMIN";
				if (roles.contains("DOCTOR")) return "DOCTOR";
				if (roles.contains("PARENT")) return "PARENT";
			}
		}
		return "UNKNOWN";
	}

	private ReportSummaryResponse toSummary(ReportRecord report) {
		return new ReportSummaryResponse(
				report.getId(),
				report.getReportReference(),
				report.getCaseId(),
				report.getCaseReference(),
				report.getAssessmentId(),
				report.getSubmissionReference(),
				report.getReportType(),
				report.getReportVersion(),
				report.getStatus(),
				report.getFileSizeBytes(),
				report.getGeneratedAt(),
				report.getCreatedAt(),
				report.getErrorMessage());
	}
}
