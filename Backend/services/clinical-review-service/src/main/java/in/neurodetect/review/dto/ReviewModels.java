package in.neurodetect.review.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.review.domain.ReviewStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class ReviewModels {

	private ReviewModels() {}

	public record StartReviewRequest(
			@NotNull UUID caseId) {}

	public record SaveNotesRequest(
			@NotBlank String noteText,
			Long expectedVersion) {}

	public record RequestInformationRequest(
			@NotBlank String reason,
			List<String> questions,
			Long expectedVersion) {}

	public record SubmitReviewRequest(
			Long expectedVersion) {}

	public record ApproveReviewRequest(
			String comments,
			Long expectedVersion,
			String aiPredictedCategory,
			Double aiConfidence,
			String doctorVerdict,
			String doctorVerifiedCategory,
			Boolean trainingConsentGranted,
			String beforePdfRef,
			String afterPdfRef,
			List<String> topTriggerQuestionIds,
			List<String> redFlagQuestionIds) {

		public ApproveReviewRequest(String comments, Long expectedVersion) {
			this(comments, expectedVersion, null, null, "CORRECT", null, false, null, null, List.of(), List.of());
		}

		public ApproveReviewRequest(
				String comments,
				Long expectedVersion,
				String aiPredictedCategory,
				Double aiConfidence,
				String doctorVerdict,
				String doctorVerifiedCategory,
				Boolean trainingConsentGranted,
				String beforePdfRef,
				String afterPdfRef) {
			this(comments, expectedVersion, aiPredictedCategory, aiConfidence, doctorVerdict,
					doctorVerifiedCategory, trainingConsentGranted, beforePdfRef, afterPdfRef, List.of(), List.of());
		}
	}

	public record ReturnReviewRequest(
			@NotBlank String reason,
			Long expectedVersion) {}

	public record ReleaseReviewRequest(
			Long expectedVersion) {}

	public record ReviewHistoryItem(
			UUID id,
			String action,
			String actorReference,
			Instant timestamp,
			String details) {}

	public record ClinicalReviewSummaryResponse(
			UUID id,
			UUID caseId,
			UUID assessmentId,
			String doctorReference,
			ReviewStatus reviewStatus,
			Long version,
			Instant createdAt,
			Instant updatedAt,
			Instant approvedAt,
			Instant releasedAt) {}

	public record ClinicalReviewDetailResponse(
			UUID id,
			UUID caseId,
			UUID assessmentId,
			String doctorReference,
			ReviewStatus reviewStatus,
			Long version,
			Instant createdAt,
			Instant updatedAt,
			Instant approvedAt,
			String approvedBy,
			Instant releasedAt,
			String releasedBy,
			String currentNoteText,
			Instant currentNoteUpdatedAt,
			List<ReviewHistoryItem> history) {}
}
