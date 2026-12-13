package in.neurodetect.questionbank.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.questionbank.question.ClinicalReviewStatus;
import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public class AdminQuestionnaireDtos {

	public record AdminQuestionnaireSummary(
			UUID id,
			String code,
			String name,
			String description,
			QuestionnaireCategory category,
			RespondentType respondentType,
			Integer minimumAgeMonths,
			Integer maximumAgeMonths,
			int latestVersion,
			QuestionnaireVersionStatus latestVersionStatus,
			Integer publishedVersion,
			Instant updatedAt) {}

	public record VersionSummary(
			UUID id,
			int versionNumber,
			QuestionnaireVersionStatus status,
			Instant publishedAt,
			Instant createdAt,
			String notes,
			long questionCount,
			String scoringConfig) {}

	public record AdminQuestionnaireDetail(
			UUID id,
			String code,
			String name,
			String description,
			QuestionnaireCategory category,
			RespondentType respondentType,
			Integer minimumAgeMonths,
			Integer maximumAgeMonths,
			Instant createdAt,
			Instant updatedAt,
			List<VersionSummary> versions) {}

	public record CreateQuestionnaireRequest(
			@NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,63}$", message = "Code must start with uppercase letter and contain uppercase letters, numbers or underscores (3-64 chars)")
			String code,
			@NotBlank String name,
			String description,
			@NotNull QuestionnaireCategory category,
			@NotNull RespondentType respondentType,
			Integer minimumAgeMonths,
			Integer maximumAgeMonths,
			String initialNotes,
			String scoringConfig) {}

	public record CreateVersionRequest(
			String notes,
			String scoringConfig,
			boolean copyFromPrevious) {}

	public record CreateQuestionRequest(
			@NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9-]{2,63}$", message = "Canonical ID format invalid")
			String canonicalQuestionId,
			int sourceQuestionNumber,
			String sourceDocument,
			@NotBlank String originalText,
			String sourceLanguage,
			int displayOrder,
			String primaryDomain,
			String responseFormat,
			String questionType,
			String allowedResponses,
			String branchingRules,
			String scoringRules,
			boolean required,
			boolean autoApprove) {}

	public record AdminQuestionDetail(
			UUID id,
			String canonicalQuestionId,
			int sourceQuestionNumber,
			String sourceDocument,
			String originalText,
			String sourceLanguage,
			int displayOrder,
			String primaryDomain,
			String responseFormat,
			String questionType,
			String allowedResponses,
			String branchingRules,
			String scoringRules,
			boolean required,
			ClinicalReviewStatus clinicalReviewStatus,
			Instant createdAt,
			String hindiText,
			String hinglishText,
			String voiceReadableText,
			String approvedHelpText) {

		public AdminQuestionDetail(
				UUID id,
				String canonicalQuestionId,
				int sourceQuestionNumber,
				String sourceDocument,
				String originalText,
				String sourceLanguage,
				int displayOrder,
				String primaryDomain,
				String responseFormat,
				String questionType,
				String allowedResponses,
				String branchingRules,
				String scoringRules,
				boolean required,
				ClinicalReviewStatus clinicalReviewStatus,
				Instant createdAt) {
			this(
					id,
					canonicalQuestionId,
					sourceQuestionNumber,
					sourceDocument,
					originalText,
					sourceLanguage,
					displayOrder,
					primaryDomain,
					responseFormat,
					questionType,
					allowedResponses,
					branchingRules,
					scoringRules,
					required,
					clinicalReviewStatus,
					createdAt,
					null,
					null,
					null,
					null);
		}
	}
}
