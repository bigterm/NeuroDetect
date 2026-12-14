package in.neurodetect.assessment.screening;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.PresentingConcern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class ScreeningDtos {

	public static final String CLINICAL_DISCLAIMER =
			"NeuroDetect screening results are algorithmic risk indicators and caregiver-reported behavioral summaries. "
			+ "They do not constitute an autonomous medical diagnosis. All diagnostic decisions and clinical treatment plans "
			+ "must be made by qualified healthcare professionals.";

	public record StartScreeningSessionRequest(
			@NotNull UUID patientId,
			String questionnaireCode,
			Integer questionnaireVersion,
			String respondentType,
			Integer ageMonths,
			String district,
			Set<PresentingConcern> presentingConcerns) {}

	public record ScreeningSessionResponse(
			UUID id,
			UUID patientId,
			String status,
			String currentQuestionId,
			String currentQuestionnaireCode,
			Integer currentQuestionnaireVersion,
			long answeredCount,
			Instant startedAt,
			Instant completedAt,
			Instant lastActivityAt) {}

	public record NextQuestionResponse(
			UUID sessionId,
			String status,
			String decisionType,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String questionText,
			String responseFormat,
			List<String> options,
			boolean isCompleted) {}

	public record SubmitResponseRequest(
			@NotBlank String answerValue,
			String originalResponseText,
			String answerSource,
			String idempotencyKey) {}

	public record ScreeningResponseDto(
			UUID id,
			UUID sessionId,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String questionText,
			String answerStatus,
			String answerValue,
			String originalResponseText,
			Instant answeredAt) {
		public ScreeningResponseDto(
				UUID id,
				UUID sessionId,
				String questionId,
				String questionnaireCode,
				int questionnaireVersion,
				String answerStatus,
				String answerValue,
				String originalResponseText,
				Instant answeredAt) {
			this(id, sessionId, questionId, questionnaireCode, questionnaireVersion, null,
					answerStatus, answerValue, originalResponseText, answeredAt);
		}
	}

	public record ScreeningResultDto(
			UUID id,
			UUID sessionId,
			String scoringVersion,
			BigDecimal score,
			String interpretation,
			String clinicalSummary,
			String domainScoresJson,
			String clinicianReviewStatus,
			Instant completedAt,
			String disclaimer) {}

	public record DoctorScreeningReviewRequest(
			@NotBlank String clinicalNotes,
			@NotBlank String reviewDecision,
			String doctorName) {}

	public record DoctorReviewItemDto(
			UUID id,
			String doctorReference,
			String doctorName,
			String clinicalNotes,
			String reviewDecision,
			Instant reviewedAt) {}

	public record DoctorScreeningReviewDetailDto(
			UUID sessionId,
			UUID patientId,
			String status,
			Instant startedAt,
			Instant completedAt,
			String questionnaireCode,
			Integer questionnaireVersion,
			ScreeningResultDto result,
			List<ScreeningResponseDto> responses,
			List<DoctorReviewItemDto> reviews) {}
}
