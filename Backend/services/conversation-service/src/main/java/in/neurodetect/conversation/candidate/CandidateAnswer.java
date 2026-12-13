package in.neurodetect.conversation.candidate;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "candidate_answers")
public class CandidateAnswer {

	@Id
	private UUID id;

	@Column(name = "conversation_id", nullable = false)
	private UUID conversationId;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "question_id", nullable = false, length = 100)
	private String questionId;

	@Column(name = "questionnaire_code", nullable = false, length = 100)
	private String questionnaireCode;

	@Column(name = "questionnaire_version", nullable = false)
	private int questionnaireVersion;

	@Column(name = "proposed_option_code", nullable = false, length = 200)
	private String proposedOptionCode;

	@Column(name = "proposed_option_label", length = 200)
	private String proposedOptionLabel;

	@Column(name = "detected_language", nullable = false, length = 12)
	private String detectedLanguage;

	@Column(name = "raw_user_text", nullable = false, columnDefinition = "text")
	private String rawUserText;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private CandidateAnswerStatus status;

	@Column(name = "source_interaction_id", nullable = false)
	private UUID sourceInteractionId;

	@Column(name = "confirmed_interaction_id")
	private UUID confirmedInteractionId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "confirmed_at")
	private Instant confirmedAt;

	protected CandidateAnswer() {
	}

	public static CandidateAnswer propose(
			UUID conversationId,
			UUID assessmentId,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion,
			String proposedOptionCode,
			String proposedOptionLabel,
			String detectedLanguage,
			String rawUserText,
			UUID sourceInteractionId,
			Instant now) {
		CandidateAnswer candidate = new CandidateAnswer();
		candidate.id = UUID.randomUUID();
		candidate.conversationId = conversationId;
		candidate.assessmentId = assessmentId;
		candidate.questionId = questionId;
		candidate.questionnaireCode = questionnaireCode;
		candidate.questionnaireVersion = questionnaireVersion;
		candidate.proposedOptionCode = proposedOptionCode;
		candidate.proposedOptionLabel = proposedOptionLabel;
		candidate.detectedLanguage = detectedLanguage;
		candidate.rawUserText = rawUserText;
		candidate.status = CandidateAnswerStatus.PENDING_CONFIRMATION;
		candidate.sourceInteractionId = sourceInteractionId;
		candidate.createdAt = now;
		candidate.updatedAt = now;
		return candidate;
	}

	public void confirm(UUID interactionId, Instant now) {
		this.status = CandidateAnswerStatus.CONFIRMED;
		this.confirmedInteractionId = interactionId;
		this.confirmedAt = now;
		this.updatedAt = now;
	}

	public void reject(UUID interactionId, Instant now) {
		this.status = CandidateAnswerStatus.REJECTED;
		this.confirmedInteractionId = interactionId;
		this.updatedAt = now;
	}

	public void supersede(Instant now) {
		this.status = CandidateAnswerStatus.SUPERSEDED;
		this.updatedAt = now;
	}

	public void expire(Instant now) {
		this.status = CandidateAnswerStatus.EXPIRED;
		this.updatedAt = now;
	}

	public UUID getId() { return id; }
	public UUID getConversationId() { return conversationId; }
	public UUID getAssessmentId() { return assessmentId; }
	public String getQuestionId() { return questionId; }
	public String getQuestionnaireCode() { return questionnaireCode; }
	public int getQuestionnaireVersion() { return questionnaireVersion; }
	public String getProposedOptionCode() { return proposedOptionCode; }
	public String getProposedOptionLabel() { return proposedOptionLabel; }
	public String getDetectedLanguage() { return detectedLanguage; }
	public String getRawUserText() { return rawUserText; }
	public CandidateAnswerStatus getStatus() { return status; }
	public UUID getSourceInteractionId() { return sourceInteractionId; }
	public UUID getConfirmedInteractionId() { return confirmedInteractionId; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public Instant getConfirmedAt() { return confirmedAt; }
}
