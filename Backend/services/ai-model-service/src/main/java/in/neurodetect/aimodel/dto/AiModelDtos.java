package in.neurodetect.aimodel.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class AiModelDtos {

	private AiModelDtos() {}

	public record ModelVersionView(
			UUID id,
			String modelTag,
			String baseModel,
			String role,
			String status,
			Double accuracyScore,
			Double asdAdhdF1,
			Double hindiParityScore,
			boolean safetyGatePassed,
			int trainingSamplesCount,
			String notes,
			String createdBy,
			Instant createdAt,
			Instant promotedAt) {}

	public record DatasetView(
			UUID id,
			String name,
			String sourceType,
			String format,
			int recordCount,
			int validRecordCount,
			boolean piiScrubbed,
			boolean consentVerified,
			String validationStatus,
			String sha256,
			String uploadedBy,
			Instant createdAt) {}

	public record DoctorFeedbackView(
			UUID id,
			UUID assessmentId,
			UUID caseId,
			Integer childAgeMonths,
			String language,
			String aiModelTag,
			String aiPredictedCategory,
			Double aiConfidence,
			String doctorVerdict,
			String doctorVerifiedCategory,
			String doctorNotesScrubbed,
			String beforePdfRef,
			String afterPdfRef,
			boolean trainingConsentGranted,
			boolean piiScrubbed,
			UUID includedInDatasetId,
			Instant createdAt) {}

	public record TrainingJobView(
			UUID id,
			String candidateModelTag,
			String baseModelTag,
			String liveModelTagDuringRun,
			String trainingMode,
			String status,
			int progressPercent,
			String metricsJson,
			String safetyReportJson,
			String errorMessage,
			String startedBy,
			Instant startedAt,
			Instant completedAt) {}

	public record InferenceLogView(
			UUID id,
			UUID assessmentId,
			Integer childAgeMonths,
			String language,
			String servedByModelTag,
			boolean usedOllama,
			long latencyMs,
			String predictedCategory,
			double confidence,
			double asdRating,
			double adhdRating,
			double asdAdhdRating,
			double normalRating,
			String promptInput,
			String qwenThinking,
			String qwenRawOutput,
			String rationale,
			Instant createdAt) {}

	public record AiModelOverviewResponse(
			ModelVersionView liveModel,
			ModelVersionView shadowModel,
			long totalDatasets,
			long totalTrainingRecords,
			long totalDoctorFeedbackCases,
			long doctorOverrideCount,
			double doctorAgreementRate,
			long pendingConsentVerifiedCases,
			long activeTrainingJobs,
			List<ModelVersionView> versions,
			List<DatasetView> datasets,
			List<TrainingJobView> jobs,
			List<DoctorFeedbackView> recentFeedback,
			List<InferenceLogView> recentInferences) {
		public AiModelOverviewResponse(
				ModelVersionView liveModel,
				ModelVersionView shadowModel,
				long totalDatasets,
				long totalTrainingRecords,
				long totalDoctorFeedbackCases,
				long doctorOverrideCount,
				double doctorAgreementRate,
				long pendingConsentVerifiedCases,
				long activeTrainingJobs,
				List<ModelVersionView> versions,
				List<DatasetView> datasets,
				List<TrainingJobView> jobs,
				List<DoctorFeedbackView> recentFeedback) {
			this(liveModel, shadowModel, totalDatasets, totalTrainingRecords, totalDoctorFeedbackCases,
					doctorOverrideCount, doctorAgreementRate, pendingConsentVerifiedCases, activeTrainingJobs,
					versions, datasets, jobs, recentFeedback, List.of());
		}
	}

	public record StartTrainingJobRequest(
			@NotBlank String candidateModelTag,
			String trainingMode, // SFT, DPO, SFT_PLUS_DPO
			List<UUID> datasetIds,
			String notes) {}

	public record DoctorFeedbackIngestRequest(
			@NotNull UUID assessmentId,
			@NotNull UUID caseId,
			Integer childAgeMonths,
			String language,
			String aiModelTag,
			@NotBlank String aiPredictedCategory,
			Double aiConfidence,
			@NotBlank String doctorVerdict, // CORRECT or OVERRIDE
			@NotBlank String doctorVerifiedCategory,
			String doctorNotes,
			List<String> topTriggerQuestionIds,
			List<String> redFlagQuestionIds,
			String beforePdfRef,
			String afterPdfRef,
			boolean trainingConsentGranted) {}

	public record ScreeningPredictRequest(
			@NotNull UUID assessmentId,
			Integer childAgeMonths,
			String language,
			String answersSummary,
			Double catAsdProb,
			Double catAdhdProb,
			Double catBothProb,
			Double catHealthyProb) {}

	public record ScreeningPredictResponse(
			String servedByModelTag,
			String predictedCategory,
			double confidence,
			String rationale,
			boolean usedOllama,
			String disclaimer) {}
}
