package in.neurodetect.conversation.assessmentclient;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AssessmentModels {

	private AssessmentModels() {
	}

	public record StartCommand(UUID participantReference, String questionnaireCode, Integer questionnaireVersion) {
		public StartCommand(UUID participantReference) {
			this(participantReference, null, null);
		}

		public StartCommand(UUID participantReference, String questionnaireCode) {
			this(participantReference, questionnaireCode, null);
		}
	}

	public record StartResult(
			UUID assessmentId,
			String status,
			String policyId,
			int policyVersion,
			String clinicalPolicyStatus,
			List<PinnedQuestionnaire> questionnaireVersions,
			long assessmentVersion) {
	}

	public record PinnedQuestionnaire(String questionnaireCode, int questionnaireVersion) {
	}

	public record AssessmentView(
			UUID assessmentId,
			UUID participantReference,
			String respondentType,
			String status,
			Integer ageMonths,
			String district,
			Integer firstConcernAgeMonths,
			Set<String> presentingConcerns,
			String policyId,
			int policyVersion,
			String clinicalPolicyStatus,
			List<PinnedQuestionnaire> questionnaireVersions,
			QuestionReference currentQuestion,
			long assessmentVersion,
			Instant createdAt,
			Instant updatedAt,
			Instant submittedAt) {
	}

	public record QuestionReference(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion) {
	}

	public record IntakeCommand(
			Integer ageMonths,
			String district,
			Integer firstConcernAgeMonths,
			Set<String> presentingConcerns,
			Long expectedAssessmentVersion) {
	}

	public record AnswerCommand(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String answerStatus,
			String normalizedAnswer,
			String originalResponseText,
			String answerSource,
			String idempotencyKey,
			Long expectedAssessmentVersion) {
	}

	public record AnswerResult(UUID answerId, int revisionNumber, RoutingOutcome routingOutcome) {
	}

	public record VersionedCommand(Long expectedAssessmentVersion) {
	}

	public record SubmitCommand(String idempotencyKey, Long expectedAssessmentVersion) {
	}

	public record SubmissionResult(
			UUID assessmentId,
			UUID snapshotId,
			String snapshotSha256,
			String status,
			Instant submittedAt,
			long assessmentVersion) {
	}

	public record RoutingOutcome(
			UUID assessmentId,
			String decision,
			Question question,
			String assessmentStatus,
			String routingReason,
			String clinicalPolicyStatus,
			long assessmentVersion) {
	}

	public record Question(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String language,
			String text,
			String responseFormat,
			List<QuestionOption> options,
			String contentStatus,
			String voiceReadableText,
			String exampleText) {

		public Question(
				String questionId,
				String questionnaireCode,
				int questionnaireVersion,
				String language,
				String text,
				String responseFormat,
				List<QuestionOption> options,
				String contentStatus) {
			this(questionId, questionnaireCode, questionnaireVersion, language, text, responseFormat,
					options, contentStatus, text, null);
		}
	}

	public record QuestionOption(String code, String label) {
	}

	public record ProgressResult(
			UUID assessmentId,
			String status,
			long presentedQuestionCount,
			long activeResponseCount,
			List<DomainCoverage> domainCoverage,
			QuestionReference currentQuestion,
			long assessmentVersion) {
	}

	public record DomainCoverage(
			String domain,
			String status,
			int resolvedQuestionCount,
			int applicableQuestionCount) {
	}
}
