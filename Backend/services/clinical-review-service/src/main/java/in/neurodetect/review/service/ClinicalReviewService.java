package in.neurodetect.review.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.review.client.AiModelFeedbackClient;
import in.neurodetect.review.client.AssessmentServiceClient;
import in.neurodetect.review.client.AssessmentServiceClient.AssessmentView;
import in.neurodetect.review.client.CaseServiceClient;
import in.neurodetect.review.client.CaseServiceClient.CaseView;
import in.neurodetect.review.client.IdentityAccessClient;
import in.neurodetect.review.client.IdentityAccessClient.ChildView;
import in.neurodetect.review.client.IdentityAccessClient.DoctorCaseItem;
import in.neurodetect.review.client.IdentityAccessClient.UserProfileView;
import in.neurodetect.review.client.NotificationEventClient;
import in.neurodetect.review.client.ReportServiceClient;
import org.springframework.beans.factory.annotation.Autowired;
import in.neurodetect.review.domain.ClinicalReviewRecord;
import in.neurodetect.review.domain.ClinicalReviewRepository;
import in.neurodetect.review.domain.ReviewAuditEventRecord;
import in.neurodetect.review.domain.ReviewAuditEventRepository;
import in.neurodetect.review.domain.ReviewDecisionRecord;
import in.neurodetect.review.domain.ReviewDecisionRepository;
import in.neurodetect.review.domain.ReviewNoteRecord;
import in.neurodetect.review.domain.ReviewNoteRepository;
import in.neurodetect.review.domain.ReviewStatus;
import in.neurodetect.review.dto.ReviewModels.ApproveReviewRequest;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewDetailResponse;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewSummaryResponse;
import in.neurodetect.review.dto.ReviewModels.ReleaseReviewRequest;
import in.neurodetect.review.dto.ReviewModels.RequestInformationRequest;
import in.neurodetect.review.dto.ReviewModels.ReturnReviewRequest;
import in.neurodetect.review.dto.ReviewModels.ReviewHistoryItem;
import in.neurodetect.review.dto.ReviewModels.SaveNotesRequest;
import in.neurodetect.review.dto.ReviewModels.StartReviewRequest;
import in.neurodetect.review.dto.ReviewModels.SubmitReviewRequest;
import in.neurodetect.review.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ClinicalReviewService {

	private static final Logger log = LoggerFactory.getLogger(ClinicalReviewService.class);

	private final ClinicalReviewRepository reviewRepository;
	private final ReviewNoteRepository noteRepository;
	private final ReviewDecisionRepository decisionRepository;
	private final ReviewAuditEventRepository auditEventRepository;
	private final CaseServiceClient caseClient;
	private final IdentityAccessClient identityClient;
	private final AssessmentServiceClient assessmentClient;
	private final ReportServiceClient reportClient;
	@Autowired(required = false)
	private NotificationEventClient notificationClient;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private AiModelFeedbackClient aiModelFeedbackClient;

	public ClinicalReviewService(
			ClinicalReviewRepository reviewRepository,
			ReviewNoteRepository noteRepository,
			ReviewDecisionRepository decisionRepository,
			ReviewAuditEventRepository auditEventRepository,
			CaseServiceClient caseClient,
			IdentityAccessClient identityClient,
			AssessmentServiceClient assessmentClient,
			ReportServiceClient reportClient) {
		this.reviewRepository = reviewRepository;
		this.noteRepository = noteRepository;
		this.decisionRepository = decisionRepository;
		this.auditEventRepository = auditEventRepository;
		this.caseClient = caseClient;
		this.identityClient = identityClient;
		this.assessmentClient = assessmentClient;
		this.reportClient = reportClient;
	}

	@Transactional
	public ClinicalReviewDetailResponse startReview(Jwt jwt, StartReviewRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only doctors can start clinical reviews.");
		}

		String token = jwt.getTokenValue();
		verifyVerifiedDoctor(token);
		CaseView caseView = requireAssignedCase(token, request.caseId());

		Optional<ClinicalReviewRecord> existing = reviewRepository.findByCaseId(request.caseId());
		if (existing.isPresent()) {
			return toDetail(existing.get(), jwt.getSubject(), role);
		}

		Instant now = Instant.now();
		UUID reviewId = UUID.randomUUID();
		ClinicalReviewRecord record = new ClinicalReviewRecord(
				reviewId,
				caseView.id(),
				caseView.assessmentId(),
				jwt.getSubject(),
				ReviewStatus.IN_PROGRESS,
				now,
				now);

		ClinicalReviewRecord saved = reviewRepository.saveAndFlush(record);

		recordAuditEvent(saved.getId(), jwt.getSubject(), "START_REVIEW", "Review initialized by assigned doctor.");

		return toDetail(saved, jwt.getSubject(), role);
	}

	@Transactional(readOnly = true)
	public ClinicalReviewDetailResponse getReview(Jwt jwt, UUID reviewId) {
		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		String role = applicationRole(jwt);
		verifyReadAccess(jwt, role, record);

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional(readOnly = true)
	public ClinicalReviewDetailResponse getReviewByCase(Jwt jwt, UUID caseId) {
		ClinicalReviewRecord record = reviewRepository.findByCaseId(caseId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found for this case.", HttpStatus.NOT_FOUND));

		String role = applicationRole(jwt);
		verifyReadAccess(jwt, role, record);

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional(readOnly = true)
	public List<ClinicalReviewSummaryResponse> getMyReviews(Jwt jwt) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only doctors have assigned clinical reviews.");
		}

		return reviewRepository.findByDoctorReferenceOrderByUpdatedAtDesc(jwt.getSubject()).stream()
				.map(this::toSummary)
				.toList();
	}

	@Transactional
	public ClinicalReviewDetailResponse saveNotes(Jwt jwt, UUID reviewId, SaveNotesRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only doctors can edit review notes.");
		}

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		verifyDoctorAssignment(jwt.getTokenValue(), record.getCaseId());
		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() == ReviewStatus.APPROVED || record.getReviewStatus() == ReviewStatus.RELEASED) {
			throw new ApiException("REVIEW_FINALIZED", "Finalized reviews cannot be modified.", HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		ReviewNoteRecord note = new ReviewNoteRecord(
				UUID.randomUUID(),
				record.getId(),
				jwt.getSubject(),
				request.noteText().trim(),
				now,
				now);
		noteRepository.save(note);

		record.setUpdatedAt(now);
		reviewRepository.save(record);

		recordAuditEvent(record.getId(), jwt.getSubject(), "SAVE_NOTES", "Draft clinical notes updated.");

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional
	public ClinicalReviewDetailResponse requestInformation(Jwt jwt, UUID reviewId, RequestInformationRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only doctors can request additional information.");
		}

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		verifyDoctorAssignment(jwt.getTokenValue(), record.getCaseId());
		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() != ReviewStatus.IN_PROGRESS && record.getReviewStatus() != ReviewStatus.NOT_STARTED) {
			throw new ApiException("INVALID_STATE_TRANSITION",
					"Information can only be requested while review is in progress.", HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		record.setReviewStatus(ReviewStatus.INFORMATION_REQUESTED);
		record.setUpdatedAt(now);
		reviewRepository.save(record);

		String details = request.reason().trim();
		if (request.questions() != null && !request.questions().isEmpty()) {
			details += " | Questions: " + String.join("; ", request.questions());
		}

		ReviewDecisionRecord decision = new ReviewDecisionRecord(
				UUID.randomUUID(),
				record.getId(),
				"REQUEST_INFORMATION",
				details,
				jwt.getSubject(),
				now);
		decisionRepository.save(decision);

		recordAuditEvent(record.getId(), jwt.getSubject(), "REQUEST_INFORMATION", details);

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional
	public ClinicalReviewDetailResponse submitReview(Jwt jwt, UUID reviewId, SubmitReviewRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only doctors can submit reviews.");
		}

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		verifyDoctorAssignment(jwt.getTokenValue(), record.getCaseId());
		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() != ReviewStatus.IN_PROGRESS
				&& record.getReviewStatus() != ReviewStatus.RETURNED_FOR_REVISION) {
			throw new ApiException("INVALID_STATE_TRANSITION",
					"Review can only be submitted from IN_PROGRESS or RETURNED_FOR_REVISION.", HttpStatus.CONFLICT);
		}

		Optional<ReviewNoteRecord> latestNote = noteRepository.findTopByReviewIdOrderByUpdatedAtDesc(record.getId());
		if (latestNote.isEmpty() || latestNote.get().getNoteText().isBlank()) {
			throw new ApiException("NOTE_REQUIRED", "Clinical review notes cannot be empty upon submission.", HttpStatus.BAD_REQUEST);
		}

		Instant now = Instant.now();
		record.setReviewStatus(ReviewStatus.READY_FOR_APPROVAL);
		record.setUpdatedAt(now);
		reviewRepository.save(record);

		ReviewDecisionRecord decision = new ReviewDecisionRecord(
				UUID.randomUUID(),
				record.getId(),
				"SUBMIT_FOR_APPROVAL",
				"Submitted for final clinical approval.",
				jwt.getSubject(),
				now);
		decisionRepository.save(decision);

		recordAuditEvent(record.getId(), jwt.getSubject(), "SUBMIT_FOR_APPROVAL", "Review submitted for approval.");

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional
	public ClinicalReviewDetailResponse approveReview(Jwt jwt, UUID reviewId, ApproveReviewRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only verified clinicians can approve clinical reviews. Administrators cannot impersonate clinicians.");
		}

		verifyVerifiedDoctor(jwt.getTokenValue());

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() != ReviewStatus.READY_FOR_APPROVAL) {
			throw new ApiException("INVALID_STATE_TRANSITION",
					"Only reviews in READY_FOR_APPROVAL can be approved.", HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		record.setReviewStatus(ReviewStatus.APPROVED);
		record.setApprovedAt(now);
		record.setApprovedBy(jwt.getSubject());
		record.setUpdatedAt(now);
		reviewRepository.save(record);

		String comments = request.comments() != null ? request.comments().trim() : "Approved by clinician.";
		ReviewDecisionRecord decision = new ReviewDecisionRecord(
				UUID.randomUUID(),
				record.getId(),
				"APPROVE",
				comments,
				jwt.getSubject(),
				now);
		decisionRepository.save(decision);

		recordAuditEvent(record.getId(), jwt.getSubject(), "APPROVE_REVIEW", comments);

		// Trigger Report Service AFTER transaction commits so report-service observes APPROVED status
		String tokenValue = jwt.getTokenValue();
		UUID approvedCaseId = record.getCaseId();
		UUID approvedAssessmentId = record.getAssessmentId();
		Runnable triggerReport = () -> reportClient.triggerReviewedReportGeneration(
				tokenValue, approvedCaseId, approvedAssessmentId);
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					triggerReport.run();
				}
			});
		} else {
			triggerReport.run();
		}

		// Non-blocking: forward doctor verify/override + before/after PDF refs to ai-model-service
		if (aiModelFeedbackClient != null && request.doctorVerdict() != null) {
			String beforeRef = request.beforePdfRef() != null
					? request.beforePdfRef()
					: "/api/reports/case/" + record.getCaseId() + "/preliminary";
			String afterRef = request.afterPdfRef() != null
					? request.afterPdfRef()
					: "/api/reports/case/" + record.getCaseId() + "/verified";
			aiModelFeedbackClient.sendDoctorFeedback(
					record.getAssessmentId(),
					record.getCaseId(),
					null,
					"en",
					request.aiPredictedCategory(),
					request.aiConfidence(),
					request.doctorVerdict(),
					request.doctorVerifiedCategory(),
					comments,
					request.topTriggerQuestionIds() != null ? request.topTriggerQuestionIds() : List.of(),
					request.redFlagQuestionIds() != null ? request.redFlagQuestionIds() : List.of(),
					beforeRef,
					afterRef,
					Boolean.TRUE.equals(request.trainingConsentGranted()));
		}

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional
	public ClinicalReviewDetailResponse returnReview(Jwt jwt, UUID reviewId, ReturnReviewRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only clinicians can return reviews for revision.");
		}

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() != ReviewStatus.READY_FOR_APPROVAL) {
			throw new ApiException("INVALID_STATE_TRANSITION",
					"Only reviews in READY_FOR_APPROVAL can be returned for revision.", HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		record.setReviewStatus(ReviewStatus.RETURNED_FOR_REVISION);
		record.setUpdatedAt(now);
		reviewRepository.save(record);

		ReviewDecisionRecord decision = new ReviewDecisionRecord(
				UUID.randomUUID(),
				record.getId(),
				"RETURN_FOR_REVISION",
				request.reason().trim(),
				jwt.getSubject(),
				now);
		decisionRepository.save(decision);

		recordAuditEvent(record.getId(), jwt.getSubject(), "RETURN_FOR_REVISION", request.reason().trim());

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional
	public ClinicalReviewDetailResponse releaseReview(Jwt jwt, UUID reviewId, ReleaseReviewRequest request) {
		String role = applicationRole(jwt);
		if (!"DOCTOR".equals(role)) {
			throw new AccessDeniedException("Only authorized clinicians can release reports to parents.");
		}

		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		assertVersion(record, request.expectedVersion());

		if (record.getReviewStatus() != ReviewStatus.APPROVED) {
			throw new ApiException("INVALID_STATE_TRANSITION",
					"Only APPROVED reviews can be released to the parent.", HttpStatus.CONFLICT);
		}

		Instant now = Instant.now();
		record.setReviewStatus(ReviewStatus.RELEASED);
		record.setReleasedAt(now);
		record.setReleasedBy(jwt.getSubject());
		record.setUpdatedAt(now);
		reviewRepository.save(record);

		ReviewDecisionRecord decision = new ReviewDecisionRecord(
				UUID.randomUUID(),
				record.getId(),
				"RELEASE",
				"Clinician released review summary to caregiver.",
				jwt.getSubject(),
				now);
		decisionRepository.save(decision);

		recordAuditEvent(record.getId(), jwt.getSubject(), "RELEASE_REVIEW", "Report released to parent.");

		if (notificationClient != null) {
			CaseView caseView = caseClient.getCaseById(record.getCaseId());
			if (caseView != null && caseView.caregiverReference() != null && !caseView.caregiverReference().isBlank()) {
				notificationClient.emit(
						"report-released-" + record.getId(),
						"report.released.v1",
						List.of(caseView.caregiverReference()),
						"REPORT",
						record.getCaseId().toString(),
						"PARENT");
			}
		}

		return toDetail(record, jwt.getSubject(), role);
	}

	@Transactional(readOnly = true)
	public List<ReviewHistoryItem> getReviewHistory(Jwt jwt, UUID reviewId) {
		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));

		String role = applicationRole(jwt);
		verifyReadAccess(jwt, role, record);

		return auditEventRepository.findByReviewIdOrderByTimestampAsc(reviewId).stream()
				.map(e -> new ReviewHistoryItem(e.getId(), e.getAction(), e.getActorReference(), e.getTimestamp(), e.getMetadataJson()))
				.toList();
	}

	// Internal service API
	@Transactional(readOnly = true)
	public ClinicalReviewDetailResponse getReviewInternal(UUID reviewId) {
		ClinicalReviewRecord record = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));
		return toDetail(record, "INTERNAL", "INTERNAL");
	}

	@Transactional(readOnly = true)
	public ClinicalReviewDetailResponse getReviewInternalByCase(UUID caseId) {
		ClinicalReviewRecord record = reviewRepository.findByCaseId(caseId)
				.orElseThrow(() -> new ApiException("REVIEW_NOT_FOUND", "Clinical review not found.", HttpStatus.NOT_FOUND));
		return toDetail(record, "INTERNAL", "INTERNAL");
	}

	private void verifyVerifiedDoctor(String token) {
		UserProfileView profile = identityClient.getCurrentProfile(token);
		if (profile == null || !"APPROVED".equalsIgnoreCase(profile.doctorVerificationStatus()) || !profile.active()) {
			throw new AccessDeniedException("Access denied: Clinician profile is not verified or active.");
		}
	}

	private void verifyDoctorAssignment(String token, UUID caseId) {
		requireAssignedCase(token, caseId);
	}

	private CaseView requireAssignedCase(String token, UUID caseId) {
		CaseView caseView = caseClient.getCaseById(caseId);
		if (caseView == null) {
			throw new ApiException("CASE_NOT_FOUND", "The requested case was not found.", HttpStatus.NOT_FOUND);
		}
		List<DoctorCaseItem> assigned = identityClient.getDoctorAssignedCases(token);
		boolean isAssigned = assigned.stream().anyMatch(c ->
				c.childId() != null
						&& c.childId().equals(caseView.childReference())
						&& c.consentActive());
		if (!isAssigned) {
			throw new AccessDeniedException("Access denied: You are not assigned to this case or caregiver consent is inactive.");
		}
		return caseView;
	}

	private void verifyReadAccess(Jwt jwt, String role, ClinicalReviewRecord record) {
		if ("ADMIN".equals(role)) {
			return;
		}
		if ("DOCTOR".equals(role)) {
			verifyDoctorAssignment(jwt.getTokenValue(), record.getCaseId());
			return;
		}
		if ("PARENT".equals(role)) {
			CaseView caseView = caseClient.getCaseById(record.getCaseId());
			if (caseView != null) {
				List<ChildView> children = identityClient.getParentChildren(jwt.getTokenValue());
				boolean ownsChild = children.stream().anyMatch(c -> c.id().equals(caseView.childReference()));
				if (ownsChild) {
					return;
				}
			}
			throw new AccessDeniedException("Access denied: You are not authorized for this child's case review.");
		}
		throw new AccessDeniedException("Unauthorized role.");
	}

	private void assertVersion(ClinicalReviewRecord record, Long expectedVersion) {
		if (expectedVersion != null && !Objects.equals(record.getVersion(), expectedVersion)) {
			throw new ObjectOptimisticLockingFailureException(
					ClinicalReviewRecord.class, record.getId());
		}
	}

	private void recordAuditEvent(UUID reviewId, String actor, String action, String metadata) {
		ReviewAuditEventRecord audit = new ReviewAuditEventRecord(
				UUID.randomUUID(),
				reviewId,
				actor,
				action,
				Instant.now(),
				metadata);
		auditEventRepository.save(audit);
	}

	private String applicationRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (!(realmAccess instanceof Map<?, ?> realm) || !(realm.get("roles") instanceof List<?> roles)) {
			throw new AccessDeniedException("Application role missing");
		}
		List<String> appRoles = roles.stream().filter(String.class::isInstance).map(String.class::cast).map(String::toUpperCase)
				.filter(role -> List.of("PARENT", "DOCTOR", "ADMIN").contains(role)).toList();
		if (appRoles.contains("ADMIN")) return "ADMIN";
		if (appRoles.contains("DOCTOR")) return "DOCTOR";
		if (appRoles.contains("PARENT")) return "PARENT";
		throw new AccessDeniedException("Application role missing");
	}

	private ClinicalReviewSummaryResponse toSummary(ClinicalReviewRecord r) {
		return new ClinicalReviewSummaryResponse(
				r.getId(),
				r.getCaseId(),
				r.getAssessmentId(),
				r.getDoctorReference(),
				r.getReviewStatus(),
				r.getVersion(),
				r.getCreatedAt(),
				r.getUpdatedAt(),
				r.getApprovedAt(),
				r.getReleasedAt());
	}

	private ClinicalReviewDetailResponse toDetail(ClinicalReviewRecord r, String viewerSubject, String role) {
		Optional<ReviewNoteRecord> latestNote = noteRepository.findTopByReviewIdOrderByUpdatedAtDesc(r.getId());

		// Privacy safeguard: If Parent or Admin views, do NOT expose unfinished private doctor draft notes
		String noteText = null;
		Instant noteUpdatedAt = null;
		if ("DOCTOR".equals(role) || "INTERNAL".equals(role)) {
			noteText = latestNote.map(ReviewNoteRecord::getNoteText).orElse(null);
			noteUpdatedAt = latestNote.map(ReviewNoteRecord::getUpdatedAt).orElse(null);
		} else if ("PARENT".equals(role) && r.getReviewStatus() == ReviewStatus.RELEASED) {
			// Released review notes are visible to the parent
			noteText = latestNote.map(ReviewNoteRecord::getNoteText).orElse(null);
			noteUpdatedAt = latestNote.map(ReviewNoteRecord::getUpdatedAt).orElse(null);
		}

		List<ReviewHistoryItem> history = auditEventRepository.findByReviewIdOrderByTimestampAsc(r.getId()).stream()
				.map(e -> new ReviewHistoryItem(e.getId(), e.getAction(), e.getActorReference(), e.getTimestamp(), e.getMetadataJson()))
				.toList();

		return new ClinicalReviewDetailResponse(
				r.getId(),
				r.getCaseId(),
				r.getAssessmentId(),
				r.getDoctorReference(),
				r.getReviewStatus(),
				r.getVersion(),
				r.getCreatedAt(),
				r.getUpdatedAt(),
				r.getApprovedAt(),
				r.getApprovedBy(),
				r.getReleasedAt(),
				r.getReleasedBy(),
				noteText,
				noteUpdatedAt,
				history);
	}
}
