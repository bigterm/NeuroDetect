package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import in.neurodetect.assessment.routing.QuestionReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "assessment_responses")
public class AssessmentResponse {

	@Id
	private UUID id;

	@Column(name = "answer_id", nullable = false)
	private UUID answerId;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "question_id", nullable = false, length = 100)
	private String questionId;

	@Column(name = "questionnaire_code", nullable = false, length = 100)
	private String questionnaireCode;

	@Column(name = "questionnaire_version", nullable = false)
	private int questionnaireVersion;

	@Enumerated(EnumType.STRING)
	@Column(name = "answer_status", nullable = false, length = 30)
	private AnswerStatus answerStatus;

	@Column(name = "normalized_answer", length = 200)
	private String normalizedAnswer;

	@Column(name = "original_response_text", columnDefinition = "text")
	private String originalResponseText;

	@Enumerated(EnumType.STRING)
	@Column(name = "answer_source", nullable = false, length = 40)
	private AnswerSource answerSource;

	@Enumerated(EnumType.STRING)
	@Column(name = "record_status", nullable = false, length = 30)
	private ResponseRecordStatus recordStatus;

	@Column(name = "idempotency_key", nullable = false, length = 128)
	private String idempotencyKey;

	@Column(name = "answered_at", nullable = false)
	private Instant answeredAt;

	@Column(name = "corrected_at")
	private Instant correctedAt;

	@Column(name = "revision_number", nullable = false)
	private int revisionNumber;

	protected AssessmentResponse() {
	}

	private AssessmentResponse(
			UUID answerId,
			UUID assessmentId,
			QuestionReference question,
			AnswerStatus answerStatus,
			String normalizedAnswer,
			String originalResponseText,
			AnswerSource answerSource,
			String idempotencyKey,
			Instant answeredAt,
			int revisionNumber) {
		this.id = UUID.randomUUID();
		this.answerId = Objects.requireNonNull(answerId, "answerId");
		this.assessmentId = Objects.requireNonNull(assessmentId, "assessmentId");
		this.questionId = question.questionId();
		this.questionnaireCode = question.questionnaireCode();
		this.questionnaireVersion = question.questionnaireVersion();
		this.answerStatus = Objects.requireNonNull(answerStatus, "answerStatus");
		this.normalizedAnswer = normalizedAnswer;
		this.originalResponseText = originalResponseText;
		this.answerSource = Objects.requireNonNull(answerSource, "answerSource");
		this.recordStatus = ResponseRecordStatus.ACTIVE;
		this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
		this.answeredAt = Objects.requireNonNull(answeredAt, "answeredAt");
		this.revisionNumber = revisionNumber;
	}

	public static AssessmentResponse firstRevision(
			UUID assessmentId,
			QuestionReference question,
			AnswerStatus answerStatus,
			String normalizedAnswer,
			String originalResponseText,
			AnswerSource answerSource,
			String idempotencyKey,
			Instant answeredAt) {
		return new AssessmentResponse(
				UUID.randomUUID(),
				assessmentId,
				question,
				answerStatus,
				normalizedAnswer,
				originalResponseText,
				answerSource,
				idempotencyKey,
				answeredAt,
				1);
	}

	public AssessmentResponse correctedRevision(
			AnswerStatus newStatus,
			String newNormalizedAnswer,
			String newOriginalResponseText,
			AnswerSource newSource,
			String newIdempotencyKey,
			Instant correctionTime) {
		if (recordStatus != ResponseRecordStatus.ACTIVE) {
			throw new IllegalStateException("Only an active response can be corrected");
		}
		this.recordStatus = ResponseRecordStatus.SUPERSEDED;
		this.correctedAt = correctionTime;
		return new AssessmentResponse(
				answerId,
				assessmentId,
				getQuestionReference(),
				newStatus,
				newNormalizedAnswer,
				newOriginalResponseText,
				newSource,
				newIdempotencyKey,
				correctionTime,
				revisionNumber + 1);
	}

	public void invalidate(Instant invalidatedAt) {
		if (recordStatus == ResponseRecordStatus.ACTIVE) {
			recordStatus = ResponseRecordStatus.INVALIDATED;
			correctedAt = invalidatedAt;
		}
	}

	public QuestionReference getQuestionReference() {
		return new QuestionReference(questionId, questionnaireCode, questionnaireVersion);
	}

	public UUID getId() {
		return id;
	}

	public UUID getAnswerId() {
		return answerId;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public String getQuestionId() {
		return questionId;
	}

	public String getQuestionnaireCode() {
		return questionnaireCode;
	}

	public int getQuestionnaireVersion() {
		return questionnaireVersion;
	}

	public AnswerStatus getAnswerStatus() {
		return answerStatus;
	}

	public String getNormalizedAnswer() {
		return normalizedAnswer;
	}

	public String getOriginalResponseText() {
		return originalResponseText;
	}

	public AnswerSource getAnswerSource() {
		return answerSource;
	}

	public ResponseRecordStatus getRecordStatus() {
		return recordStatus;
	}

	public String getIdempotencyKey() {
		return idempotencyKey;
	}

	public Instant getAnsweredAt() {
		return answeredAt;
	}

	public Instant getCorrectedAt() {
		return correctedAt;
	}

	public int getRevisionNumber() {
		return revisionNumber;
	}
}
