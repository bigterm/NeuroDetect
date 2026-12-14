package in.neurodetect.identity.access;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class IdentityModels {
	private IdentityModels() {}

	public record Profile(UUID id, String subject, String email, String displayName, String phoneNumber,
			String preferredLanguage, String accountType, String doctorVerificationStatus, boolean active,
			String medicalRegistrationNumber, String specialty, String hospitalAffiliation,
			Instant verificationSubmittedAt, Instant verificationReviewedAt, String verificationNotes) {
		// Convenience constructor for tests/backwards-compatibility
		public Profile(UUID id, String subject, String email, String displayName, String phoneNumber,
				String preferredLanguage, String accountType, String doctorVerificationStatus, boolean active) {
			this(id, subject, email, displayName, phoneNumber, preferredLanguage, accountType,
					doctorVerificationStatus, active, null, null, null, null, null, null);
		}
	}

	public record UpdateProfile(@NotBlank @Size(max = 160) String displayName,
			@Size(max = 40) String phoneNumber,
			@NotBlank @Pattern(regexp = "en|hi|hi-Latn") String preferredLanguage) {}

	public record Child(UUID id, String displayName, LocalDate birthDate, String relationshipType,
			String state, String district) {
		public Child(UUID id, String displayName, LocalDate birthDate, String relationshipType) {
			this(id, displayName, birthDate, relationshipType, null, null);
		}
	}

	public record CreateChild(@NotBlank @Size(max = 160) String displayName, @Past LocalDate birthDate,
			@NotBlank @Size(max = 40) String relationshipType,
			@Size(max = 80) String state,
			@Size(max = 120) String district) {
		public CreateChild(String displayName, LocalDate birthDate, String relationshipType) {
			this(displayName, birthDate, relationshipType, null, null);
		}
	}

	public record UpdateChild(@NotBlank @Size(max = 160) String displayName, @Past LocalDate birthDate,
			@NotBlank @Size(max = 40) String relationshipType,
			@Size(max = 80) String state,
			@Size(max = 120) String district) {
		public UpdateChild(String displayName, LocalDate birthDate, String relationshipType) {
			this(displayName, birthDate, relationshipType, null, null);
		}
	}

	public record ChildDetail(UUID id, String displayName, LocalDate birthDate, String relationshipType,
			String state, String district,
			boolean hasActiveConsent, Instant consentGrantedAt, int assessmentCount) {
		public ChildDetail(UUID id, String displayName, LocalDate birthDate, String relationshipType,
				boolean hasActiveConsent, Instant consentGrantedAt, int assessmentCount) {
			this(id, displayName, birthDate, relationshipType, null, null, hasActiveConsent, consentGrantedAt, assessmentCount);
		}
	}

	public record ChildAccess(UUID childId, boolean allowed, String permission, String reason) {}

	public record DoctorDecision(@NotNull UUID doctorProfileId, @NotNull boolean approved) {}

	public record DoctorVerificationDecision(@NotNull UUID doctorProfileId,
			@NotBlank @Pattern(regexp = "APPROVED|REJECTED|SUSPENDED|PENDING") String status,
			String notes) {}

	public record AccessGrant(@NotNull UUID childId, @NotNull UUID doctorProfileId,
			@NotBlank String permission, Instant expiresAt) {}

	public record Consent(@NotNull UUID childId, @NotNull UUID consentVersionId, UUID doctorProfileId) {}

	public record ConsentVersionView(UUID id, String code, int version, String title, String content, Instant effectiveAt) {}

	public record ConsentStatusView(UUID childId, boolean hasActiveConsent, UUID consentRecordId,
			UUID consentVersionId, String consentCode, Integer consentVersion, Instant grantedAt, Instant revokedAt) {}

	public record StartChildAssessmentCommand(
			@NotBlank @Size(max = 12) String language,
			UUID conversationId,
			UUID assessmentId) {
		public StartChildAssessmentCommand(String language) {
			this(language, null, null);
		}
	}

	public record ChildAssessmentItem(UUID id, UUID childId, String childDisplayName, UUID conversationId,
			UUID assessmentId, String status, Instant startedAt, Instant completedAt) {}

	public record ParentDashboardStats(String caregiverName, int registeredChildrenCount,
			int activeAssessmentsCount, int completedAssessmentsCount, List<ChildAssessmentItem> recentAssessments) {}

	// --- Doctor Portal Models ---

	public record DoctorOnboardingRequest(
			@NotBlank @Size(max = 160) String displayName,
			@Size(max = 40) String phoneNumber,
			@NotBlank @Size(max = 80) String medicalRegistrationNumber,
			@NotBlank @Size(max = 120) String specialty,
			@Size(max = 200) String hospitalAffiliation) {}

	public record DoctorProfileUpdateRequest(
			@NotBlank @Size(max = 160) String displayName,
			@Size(max = 40) String phoneNumber,
			@NotBlank @Pattern(regexp = "en|hi|hi-Latn") String preferredLanguage,
			@Size(max = 80) String medicalRegistrationNumber,
			@Size(max = 120) String specialty,
			@Size(max = 200) String hospitalAffiliation) {}

	public record DoctorDashboardStats(
			String doctorName,
			String verificationStatus,
			boolean active,
			int assignedCaseCount,
			int casesAwaitingReview,
			List<DoctorCaseSummary> recentCases) {}

	public record DoctorCaseSummary(
			UUID caseId,
			UUID childId,
			UUID clinicalCaseId,
			UUID assessmentId,
			String caseReference,
			String childDisplayName,
			String childAge,
			String assessmentStatus,
			String reviewStatus,
			String permission,
			Instant assignedAt,
			boolean consentActive) {}

	public record DoctorAssessmentSummary(
			Integer ageMonths,
			String district,
			Integer firstConcernAgeMonths,
			String presentingConcerns,
			Instant startedAt,
			Instant completedAt) {}

	public record DoctorQuestionHistoryItem(
			String questionId,
			String prompt,
			String confirmedOptionCode,
			String confirmedOptionLabel,
			Instant confirmedAt) {}

	public record DoctorCaseDetail(
			UUID caseId,
			UUID clinicalCaseId,
			String caseReference,
			UUID childId,
			String childDisplayName,
			String childAge,
			String assessmentStatus,
			String reviewStatus,
			String permission,
			Instant assignedAt,
			Instant expiresAt,
			boolean consentActive,
			Instant consentGrantedAt,
			UUID conversationId,
			UUID assessmentId,
			DoctorAssessmentSummary assessmentSummary,
			List<DoctorQuestionHistoryItem> questionHistory) {}

	// ==================== ADMIN PORTAL MODELS ====================

	public record AdminAuditEventSummary(
			UUID id,
			Instant occurredAt,
			String actorSubject,
			String eventType,
			String targetType,
			String targetId,
			String outcome,
			String detailsJson) {}

	public record AdminDashboardStats(
			long parentAccounts,
			long pendingDoctorApplications,
			long activeVerifiedDoctors,
			Map<String, Long> assessmentsByStatus,
			List<String> systemWarnings,
			List<AdminAuditEventSummary> recentAdminActions) {}

	public record AdminUserSummary(
			UUID id,
			String keycloakSubject,
			String email,
			String displayName,
			String accountType,
			String doctorVerificationStatus,
			boolean active,
			Instant createdAt) {}

	public record AdminUserDetail(
			UUID id,
			String keycloakSubject,
			String email,
			String displayName,
			String phoneNumber,
			String preferredLanguage,
			String accountType,
			String doctorVerificationStatus,
			String medicalRegistrationNumber,
			String specialty,
			String hospitalAffiliation,
			boolean active,
			Instant createdAt,
			Instant updatedAt,
			List<AdminAuditEventSummary> auditHistory) {}

	public record AdminUserStatusUpdateRequest(
			@NotNull Boolean active,
			@NotBlank @Size(max = 250) String reason) {}

	public record AdminDoctorQueueItem(
			UUID id,
			String displayName,
			String email,
			String phoneNumber,
			String medicalRegistrationNumber,
			String specialty,
			String hospitalAffiliation,
			String doctorVerificationStatus,
			boolean active,
			Instant verificationSubmittedAt,
			Instant verificationReviewedAt,
			String verificationNotes) {}

	public record AdminDoctorVerificationRequest(
			@NotBlank @Pattern(regexp = "APPROVED|REJECTED|SUSPENDED|PENDING") String status,
			@NotBlank @Size(max = 1000) String notes) {}

	public record AdminEligibleCase(
			UUID childId,
			String childDisplayName,
			String childAge,
			String assessmentStatus,
			Instant assessmentStartedAt,
			boolean consentActive) {}

	public record AdminEligibleDoctor(
			UUID doctorProfileId,
			String displayName,
			String medicalRegistrationNumber,
			String specialty,
			String hospitalAffiliation) {}

	public record AdminPatientSummary(
			UUID childId,
			String displayName,
			LocalDate birthDate,
			String relationshipType,
			UUID assessmentId,
			String assessmentStatus,
			Instant registeredAt,
			UUID clinicalCaseId,
			String caseReference,
			String assignedDoctorName) {}

	public record AdminCaseAssignmentSummary(
			UUID grantId,
			UUID childId,
			String childDisplayName,
			String childAge,
			UUID doctorProfileId,
			String doctorDisplayName,
			String doctorRegistrationNumber,
			String permission,
			Instant grantedAt,
			Instant expiresAt,
			Instant revokedAt,
			String assignmentStatus) {}

	public record AdminCreateAssignmentRequest(
			@NotNull UUID childId,
			@NotNull UUID doctorProfileId,
			@NotBlank @Pattern(regexp = "VIEW_CASE|REVIEW_ASSESSMENT") String permission,
			Instant expiresAt) {}

	public record PagedResult<T>(
			List<T> items,
			int page,
			int size,
			long totalElements,
			int totalPages) {}
}
