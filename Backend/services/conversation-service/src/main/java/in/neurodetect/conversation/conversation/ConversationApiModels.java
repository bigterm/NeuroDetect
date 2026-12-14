package in.neurodetect.conversation.conversation;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ConversationApiModels {

	private ConversationApiModels() {
	}

	public enum InputType {
		STRUCTURED_ANSWER,
		INTAKE_RESPONSE,
		USER_COMMAND,
		FREE_TEXT
	}

	public enum IntakeField {
		AGE_MONTHS,
		DISTRICT,
		FIRST_CONCERN_AGE_MONTHS,
		PRESENTING_CONCERNS
	}

	public enum NextAction {
		AWAIT_USER_INPUT,
		AWAIT_USER_CONFIRMATION,
		PAUSED,
		READY_TO_SUBMIT,
		SUBMITTED,
		INSUFFICIENT_INFORMATION,
		CLINICAL_REVIEW_REQUIRED,
		CONTENT_UNAVAILABLE
	}

	public record StartConversationRequest(
			UUID assessmentId,
			UUID participantReference,
			@Size(max = 64)
			@Pattern(regexp = "CASST_(ASD|ADHD|COMBINED)_PARENT") String questionnaireCode,
			@Min(1) Integer questionnaireVersion,
			@NotBlank @Size(max = 12) String language,
			@NotBlank @Size(max = 128) String clientRequestId,
			@Size(max = 20) String interactionMode) {

		public StartConversationRequest(
				UUID assessmentId,
				UUID participantReference,
				String questionnaireCode,
				Integer questionnaireVersion,
				String language,
				String clientRequestId) {
			this(assessmentId, participantReference, questionnaireCode, questionnaireVersion, language, clientRequestId, null);
		}
	}

	public record UpdatePreferencesRequest(
			@Size(max = 12) String language,
			@Size(max = 20) String interactionMode) {
	}

	public record MessageRequest(
			@NotBlank @Size(max = 128) String clientRequestId,
			@NotNull InputType inputType,
			@Pattern(regexp = "[A-Z][A-Z0-9-]{2,99}") String questionId,
			Integer questionnaireVersion,
			@Valid StructuredAnswer answer,
			@Valid IntakeResponse intake,
			@Size(max = 2000) String text,
			@Size(max = 40) String command) {
	}

	public record StructuredAnswer(
			@Size(max = 200) String optionCode,
			@Size(max = 30) String answerStatus) {
	}

	public record IntakeResponse(
			@NotNull IntakeField field,
			Integer integerValue,
			@Size(max = 120) String textValue,
			@Size(max = 8) Set<@NotBlank @Size(max = 50) String> values) {
	}

	public record LifecycleRequest(
			@NotBlank @Size(max = 128) String clientRequestId) {
	}

	public record CandidateActionRequest(
			@NotBlank @Size(max = 128) String clientRequestId,
			UUID candidateId) {
	}

	public record CandidateAnswerView(
			UUID candidateId,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String proposedOptionCode,
			String proposedOptionLabel,
			String detectedLanguage,
			String status,
			Instant createdAt) {
	}

	public record ConversationResponse(
			UUID conversationId,
			UUID assessmentId,
			ConversationStatus conversationStatus,
			String assessmentStatus,
			String language,
			NextAction nextAction,
			MessageView message,
			QuestionView question,
			CandidateAnswerView candidateAnswer,
			long assessmentVersion,
			UUID submissionReference,
			boolean developmentOnly,
			String interactionMode) {

		public ConversationResponse(
				UUID conversationId,
				UUID assessmentId,
				ConversationStatus conversationStatus,
				String assessmentStatus,
				String language,
				NextAction nextAction,
				MessageView message,
				QuestionView question,
				CandidateAnswerView candidateAnswer,
				long assessmentVersion,
				UUID submissionReference,
				boolean developmentOnly) {
			this(conversationId, assessmentId, conversationStatus, assessmentStatus, language,
					nextAction, message, question, candidateAnswer, assessmentVersion,
					submissionReference, developmentOnly, InteractionMode.TEXT_AND_AUDIO.name());
		}

		public ConversationResponse(
				UUID conversationId,
				UUID assessmentId,
				ConversationStatus conversationStatus,
				String assessmentStatus,
				String language,
				NextAction nextAction,
				MessageView message,
				QuestionView question,
				long assessmentVersion,
				UUID submissionReference,
				boolean developmentOnly) {
			this(conversationId, assessmentId, conversationStatus, assessmentStatus, language,
					nextAction, message, question, null, assessmentVersion,
					submissionReference, developmentOnly, InteractionMode.TEXT_AND_AUDIO.name());
		}
	}

	public record ConversationSummaryResponse(
			UUID conversationId,
			UUID assessmentId,
			UUID participantReference,
			ConversationStatus conversationStatus,
			String assessmentStatus,
			String language,
			long assessmentVersion,
			UUID submissionReference,
			Instant createdAt,
			Instant updatedAt,
			Instant lastMessageAt,
			Instant completedAt,
			String interactionMode) {

		public ConversationSummaryResponse(
				UUID conversationId,
				UUID assessmentId,
				UUID participantReference,
				ConversationStatus conversationStatus,
				String assessmentStatus,
				String language,
				long assessmentVersion,
				UUID submissionReference,
				Instant createdAt,
				Instant updatedAt,
				Instant lastMessageAt,
				Instant completedAt) {
			this(conversationId, assessmentId, participantReference, conversationStatus, assessmentStatus,
					language, assessmentVersion, submissionReference, createdAt, updatedAt,
					lastMessageAt, completedAt, InteractionMode.TEXT_AND_AUDIO.name());
		}
	}

	public record MessageView(
			UUID id,
			long sequenceNumber,
			String role,
			String type,
			String text,
			String language,
			String questionId,
			String questionnaireCode,
			Integer questionnaireVersion,
			Instant createdAt) {
	}

	public record QuestionView(
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String responseFormat,
			List<OptionView> options,
			String contentStatus,
			String voiceReadableText,
			String exampleText) {

		public QuestionView(
				String questionId,
				String questionnaireCode,
				int questionnaireVersion,
				String responseFormat,
				List<OptionView> options,
				String contentStatus) {
			this(questionId, questionnaireCode, questionnaireVersion, responseFormat, options, contentStatus, null, null);
		}
	}

	public record OptionView(String code, String label) {
	}

	public record MessagePageResponse(
			int page,
			int size,
			long totalElements,
			int totalPages,
			List<MessageView> messages) {
	}

	public record ProgressResponse(
			UUID conversationId,
			UUID assessmentId,
			String assessmentStatus,
			long presentedQuestionCount,
			long activeResponseCount,
			List<DomainProgress> domains,
			boolean furtherResponsesNeeded,
			boolean resumable,
			long assessmentVersion) {
	}

	public record DomainProgress(
			String domain,
			String status,
			int resolvedQuestionCount,
			int applicableQuestionCount) {
	}
}
