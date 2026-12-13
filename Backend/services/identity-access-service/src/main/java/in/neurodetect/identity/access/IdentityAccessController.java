package in.neurodetect.identity.access;

import static in.neurodetect.identity.access.IdentityModels.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1")
public class IdentityAccessController {
	private final IdentityAccessService service;
	private final byte[] assessmentServiceKey;

	public IdentityAccessController(
			IdentityAccessService service,
			@Value("${neurodetect.internal.assessment-service-key:}") String assessmentServiceKey) {
		this.service = service;
		this.assessmentServiceKey = assessmentServiceKey == null
				? new byte[0]
				: assessmentServiceKey.getBytes(StandardCharsets.UTF_8);
	}

	@PostMapping("/internal/assessments/submitted")
	public ResponseEntity<Void> assessmentSubmitted(
			@RequestHeader(name = "X-NeuroDetect-Service-Key", required = false) String serviceKey,
			@Valid @RequestBody AssessmentSubmissionNotification request) {
		byte[] suppliedKey = serviceKey == null ? new byte[0] : serviceKey.getBytes(StandardCharsets.UTF_8);
		if (assessmentServiceKey.length == 0 || suppliedKey.length == 0
				|| !MessageDigest.isEqual(assessmentServiceKey, suppliedKey)) {
			return ResponseEntity.status(403).build();
		}
		service.recordAssessmentSubmission(request.assessmentId(), request.caseId(), request.caseReference());
		return ResponseEntity.noContent().build();
	}

	public record AssessmentSubmissionNotification(
			@NotNull UUID assessmentId,
			@NotNull UUID caseId,
			@NotBlank String caseReference) {}

	@PostMapping("/profiles/self")
	public Profile initialize(@AuthenticationPrincipal Jwt jwt) { return service.ensureProfile(jwt); }

	@GetMapping("/me")
	public Profile me(@AuthenticationPrincipal Jwt jwt) { return service.profile(jwt.getSubject()); }

	@PutMapping("/profiles/self")
	@PreAuthorize("hasRole('PARENT')")
	public Profile updateProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfile request) {
		return service.updateProfile(jwt, request);
	}

	// ==================== PARENT PORTAL ====================

	@PostMapping("/children")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Child> createChild(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateChild request) {
		Child child = service.createChild(jwt, request);
		return ResponseEntity.created(URI.create("/api/v1/children/" + child.id())).body(child);
	}

	@GetMapping("/children")
	@PreAuthorize("hasRole('PARENT')")
	public List<Child> children(@AuthenticationPrincipal Jwt jwt) { return service.children(jwt); }

	@GetMapping("/children/{childId}")
	@PreAuthorize("hasRole('PARENT')")
	public ChildDetail childDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) {
		return service.childDetail(jwt, childId);
	}

	@PutMapping("/children/{childId}")
	@PreAuthorize("hasRole('PARENT')")
	public ChildDetail updateChild(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId, @Valid @RequestBody UpdateChild request) {
		return service.updateChild(jwt, childId, request);
	}

	@DeleteMapping("/children/{childId}")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Void> deleteChild(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) {
		service.deleteChild(jwt, childId);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/access/children/{childId}")
	public ChildAccess access(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) { return service.childAccess(jwt, childId); }

	@GetMapping("/consents/active-version")
	@PreAuthorize("hasRole('PARENT')")
	public ConsentVersionView activeConsentVersion() {
		return service.activeConsentVersion();
	}

	@GetMapping("/consents/children/{childId}")
	@PreAuthorize("hasRole('PARENT')")
	public ConsentStatusView childConsent(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) {
		return service.childConsent(jwt, childId);
	}

	@PostMapping("/consents")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Map<String, UUID>> consent(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Consent request) {
		UUID id = service.recordConsent(jwt, request);
		return ResponseEntity.created(URI.create("/api/v1/consents/" + id)).body(Map.of("id", id));
	}

	@PostMapping("/consents/children/{childId}/withdraw")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Void> withdrawConsent(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) {
		service.withdrawConsent(jwt, childId);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/children/{childId}/assessments/start")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<ChildAssessmentItem> startAssessment(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID childId, @Valid @RequestBody StartChildAssessmentCommand command) {
		ChildAssessmentItem item = service.startChildAssessment(jwt, childId, command);
		return ResponseEntity.created(URI.create("/api/v1/children/" + childId + "/assessments/" + item.id())).body(item);
	}

	@GetMapping("/parent/assessments")
	@PreAuthorize("hasRole('PARENT')")
	public List<ChildAssessmentItem> parentAssessments(@AuthenticationPrincipal Jwt jwt) {
		return service.parentAssessments(jwt);
	}

	@GetMapping("/children/{childId}/assessments")
	@PreAuthorize("hasRole('PARENT')")
	public List<ChildAssessmentItem> childAssessments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID childId) {
		return service.childAssessments(jwt, childId);
	}

	@GetMapping("/parent/dashboard/stats")
	@PreAuthorize("hasRole('PARENT')")
	public ParentDashboardStats dashboardStats(@AuthenticationPrincipal Jwt jwt) {
		return service.dashboardStats(jwt);
	}

	@DeleteMapping("/parent/assessments/{assessmentId}")
	@PreAuthorize("hasRole('PARENT')")
	public ResponseEntity<Void> deleteAssessment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID assessmentId) {
		service.deleteAssessment(jwt, assessmentId);
		return ResponseEntity.noContent().build();
	}

	// ==================== DOCTOR PORTAL ====================

	@GetMapping("/doctor/profile")
	@PreAuthorize("hasRole('DOCTOR')")
	public Profile doctorProfile(@AuthenticationPrincipal Jwt jwt) {
		return service.doctorProfile(jwt);
	}

	@PutMapping("/doctor/onboarding")
	@PreAuthorize("hasRole('DOCTOR')")
	public Profile submitDoctorOnboarding(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DoctorOnboardingRequest request) {
		return service.submitDoctorOnboarding(jwt, request);
	}

	@PutMapping("/doctor/profile")
	@PreAuthorize("hasRole('DOCTOR')")
	public Profile updateDoctorProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DoctorProfileUpdateRequest request) {
		return service.updateDoctorProfile(jwt, request);
	}

	@GetMapping("/doctor/dashboard/stats")
	@PreAuthorize("hasRole('DOCTOR')")
	public DoctorDashboardStats doctorDashboardStats(@AuthenticationPrincipal Jwt jwt) {
		return service.doctorDashboardStats(jwt);
	}

	@GetMapping("/doctor/cases")
	@PreAuthorize("hasRole('DOCTOR')")
	public List<DoctorCaseSummary> doctorAssignedCases(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return service.doctorAssignedCases(jwt, search, status, page, size);
	}

	@GetMapping("/doctor/cases/{caseId}")
	@PreAuthorize("hasRole('DOCTOR')")
	public DoctorCaseDetail doctorCaseDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID caseId) {
		return service.doctorCaseDetail(jwt, caseId);
	}

	// ==================== ADMIN ENDPOINTS ====================

	@GetMapping("/admin/dashboard/stats")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminDashboardStats adminDashboardStats(@AuthenticationPrincipal Jwt jwt) {
		return service.adminDashboardStats(jwt);
	}

	@GetMapping("/admin/patients")
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<AdminPatientSummary> adminGetPatients(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return service.adminGetPatients(jwt, search, status, page, size);
	}

	@GetMapping("/admin/users")
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<AdminUserSummary> adminGetUsers(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String role,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return service.adminGetUsers(jwt, search, role, status, page, size);
	}

	@GetMapping("/admin/users/{userId}")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminUserDetail adminGetUserDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
		return service.adminGetUserDetail(jwt, userId);
	}

	@PostMapping("/admin/users/{userId}/status")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> adminUpdateUserStatus(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID userId,
			@Valid @RequestBody AdminUserStatusUpdateRequest request) {
		service.adminUpdateUserStatus(jwt, userId, request);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/admin/doctors")
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<AdminDoctorQueueItem> adminGetDoctors(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String status,
			@RequestParam(required = false) String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return service.adminGetDoctorsQueue(jwt, status, search, page, size);
	}

	@GetMapping("/admin/doctors/{doctorId}")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminDoctorQueueItem adminGetDoctorDetail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID doctorId) {
		return service.adminGetDoctorDetail(jwt, doctorId);
	}

	@PostMapping("/admin/doctors/{doctorId}/verification")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> adminReviewDoctorVerification(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID doctorId,
			@Valid @RequestBody AdminDoctorVerificationRequest request) {
		service.adminReviewDoctorVerification(jwt, doctorId, request);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/admin/assignments")
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<AdminCaseAssignmentSummary> adminGetAssignments(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String status,
			@RequestParam(required = false) String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return service.adminGetAssignments(jwt, status, search, page, size);
	}

	@GetMapping("/admin/assignments/eligible-cases")
	@PreAuthorize("hasRole('ADMIN')")
	public List<AdminEligibleCase> adminGetEligibleCases(@AuthenticationPrincipal Jwt jwt) {
		return service.adminGetEligibleCases(jwt);
	}

	@GetMapping("/admin/assignments/eligible-doctors")
	@PreAuthorize("hasRole('ADMIN')")
	public List<AdminEligibleDoctor> adminGetEligibleDoctors(@AuthenticationPrincipal Jwt jwt) {
		return service.adminGetEligibleDoctors(jwt);
	}

	@PostMapping("/admin/assignments")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Map<String, UUID>> adminCreateAssignment(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody AdminCreateAssignmentRequest request) {
		UUID grantId = service.adminCreateAssignment(jwt, request);
		return ResponseEntity.created(URI.create("/api/v1/admin/assignments/" + grantId)).body(Map.of("id", grantId));
	}

	@DeleteMapping("/admin/assignments/{grantId}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> adminRevokeAssignment(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID grantId,
			@RequestParam(required = false, defaultValue = "Revoked by administrator") String reason) {
		service.adminRevokeAssignment(jwt, grantId, reason);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/admin/audit-events")
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<AdminAuditEventSummary> adminGetAuditEvents(
			@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String eventType,
			@RequestParam(required = false) String outcome,
			@RequestParam(required = false) String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size) {
		return service.adminGetAuditEvents(jwt, eventType, outcome, search, page, size);
	}

	@PostMapping("/admin/doctors/decision")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> decide(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DoctorDecision request) {
		service.decideDoctor(jwt, request); return ResponseEntity.noContent().build();
	}

	@PostMapping("/admin/doctors/verification")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> decideDoctorVerification(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody DoctorVerificationDecision request) {
		service.decideDoctorVerification(jwt, request); return ResponseEntity.noContent().build();
	}

	@PostMapping("/admin/access-grants")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Map<String, UUID>> grant(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AccessGrant request) {
		UUID id = service.grantAccess(jwt, request);
		return ResponseEntity.created(URI.create("/api/v1/admin/access-grants/" + id)).body(Map.of("id", id));
	}
}
