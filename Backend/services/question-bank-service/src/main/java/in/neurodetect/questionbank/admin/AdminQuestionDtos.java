package in.neurodetect.questionbank.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class AdminQuestionDtos {

	public record AdminOptionDto(
			String code,
			String englishLabel,
			String hindiLabel,
			String hinglishLabel,
			int order,
			String signalCategory,
			int scoringWeight) {
		public AdminOptionDto(String code, String englishLabel, String hindiLabel, String hinglishLabel, int order) {
			this(code, englishLabel, hindiLabel, hinglishLabel, order, "CONTEXT_MEDICAL", 0);
		}
	}

	public record AdminQuestionRow(
			UUID id,
			String canonicalQuestionId,
			String canonicalAlias,
			String category,
			String primaryDomain,
			String sourcePage,
			String sourceDocument,
			int displayOrder,
			String previewText,
			String englishText,
			String hindiText,
			String hinglishText,
			String approvedHelpText,
			int optionsCount,
			List<AdminOptionDto> options,
			String status,
			String clinicalReviewStatus,
			Instant updatedAt,
			int minAgeMonths,
			int maxAgeMonths,
			boolean differential,
			boolean redFlag,
			boolean medicalRuleOut,
			String settingContext,
			double informationWeight,
			String exampleText) {}

	public record AdminQuestionMetrics(
			long totalQuestions,
			long asdQuestions,
			long adhdQuestions,
			long commonQuestions,
			long publishedQuestions,
			long archivedQuestions) {}

	public record AdminQuestionPage(
			List<AdminQuestionRow> content,
			long totalElements,
			int totalPages,
			int page,
			int size,
			AdminQuestionMetrics metrics) {}

	public record CreateAdminOptionRequest(
			@NotBlank String code,
			@NotBlank String englishLabel,
			String hindiLabel,
			String hinglishLabel,
			int order) {}

	public record CreateAdminQuestionRequest(
			@NotBlank String category,
			String canonicalQuestionId,
			String primaryDomain,
			String sourcePage,
			String sourceDocument,
			String questionType,
			@NotBlank String englishText,
			String englishHelp,
			String hindiText,
			String hindiHelp,
			String hinglishText,
			String hinglishHelp,
			List<CreateAdminOptionRequest> options,
			String status) {}

	public record UpdateAdminQuestionRequest(
			String primaryDomain,
			String sourcePage,
			@NotBlank String englishText,
			String englishHelp,
			String hindiText,
			String hindiHelp,
			String hinglishText,
			String hinglishHelp,
			List<CreateAdminOptionRequest> options,
			String status) {}

	public record ExportPdfRequest(
			String category,
			String language,
			String status,
			String scope) {}
}
