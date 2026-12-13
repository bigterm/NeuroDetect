package in.neurodetect.report.dto;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.report.domain.ReportStatus;
import in.neurodetect.report.domain.ReportType;
import jakarta.validation.constraints.NotNull;

public final class ReportModels {

	private ReportModels() {}

	public record GenerateReportRequest(
			UUID caseId,
			UUID assessmentId,
			ReportType reportType,
			String language) {}

	public record ReportSummaryResponse(
			UUID id,
			String reportReference,
			UUID caseId,
			String caseReference,
			UUID assessmentId,
			String submissionReference,
			ReportType reportType,
			int reportVersion,
			ReportStatus status,
			Long fileSizeBytes,
			Instant generatedAt,
			Instant createdAt,
			String errorMessage) {}

	public record ReportStatusResponse(
			UUID id,
			String reportReference,
			ReportStatus status,
			Instant generatedAt,
			String errorMessage) {}
}
