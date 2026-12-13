package in.neurodetect.cases.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.cases.domain.CaseStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class CaseModels {

	private CaseModels() {}

	public record CreateCaseRequest(
			@NotNull UUID assessmentId,
			@NotBlank String submissionReference,
			@NotNull UUID childReference,
			@NotBlank String caregiverReference,
			Instant submittedAt
	) {}

	public record UpdateCaseStatusRequest(
			@NotNull CaseStatus newStatus,
			@NotBlank String reason
	) {}

	public record CaseSummaryResponse(
			UUID id,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			UUID childReference,
			String caregiverReference,
			CaseStatus status,
			Instant createdAt,
			Instant updatedAt,
			String childDisplayName,
			String assignedDoctorName
	) {}

	public record CaseDetailResponse(
			UUID id,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			UUID childReference,
			String caregiverReference,
			CaseStatus status,
			Instant createdAt,
			Instant updatedAt,
			long version,
			String childDisplayName,
			String assignedDoctorName,
			List<CaseStatusHistoryItem> history
	) {}

	public record CaseStatusHistoryItem(
			UUID id,
			UUID caseId,
			CaseStatus previousStatus,
			CaseStatus newStatus,
			String actorReference,
			String reason,
			Instant createdAt
	) {}

	public record PagedResult<T>(
			List<T> content,
			int page,
			int size,
			long totalElements,
			int totalPages
	) {}
}
