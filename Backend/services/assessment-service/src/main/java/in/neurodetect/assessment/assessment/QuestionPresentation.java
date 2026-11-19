package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.routing.QuestionReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "question_presentations")
public class QuestionPresentation {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "question_id", nullable = false, length = 100)
	private String questionId;

	@Column(name = "questionnaire_code", nullable = false, length = 100)
	private String questionnaireCode;

	@Column(name = "questionnaire_version", nullable = false)
	private int questionnaireVersion;

	@Column(name = "presentation_sequence", nullable = false)
	private int presentationSequence;

	@Column(name = "routing_decision_id", nullable = false)
	private UUID routingDecisionId;

	@Column(name = "presented_at", nullable = false)
	private Instant presentedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "presentation_status", nullable = false, length = 30)
	private PresentationStatus presentationStatus;

	protected QuestionPresentation() {
	}

	public static QuestionPresentation create(
			UUID assessmentId,
			QuestionReference question,
			int sequence,
			UUID routingDecisionId,
			Instant presentedAt) {
		QuestionPresentation presentation = new QuestionPresentation();
		presentation.id = UUID.randomUUID();
		presentation.assessmentId = assessmentId;
		presentation.questionId = question.questionId();
		presentation.questionnaireCode = question.questionnaireCode();
		presentation.questionnaireVersion = question.questionnaireVersion();
		presentation.presentationSequence = sequence;
		presentation.routingDecisionId = routingDecisionId;
		presentation.presentedAt = presentedAt;
		presentation.presentationStatus = PresentationStatus.PRESENTED;
		return presentation;
	}

	public void markAnswered() {
		presentationStatus = PresentationStatus.ANSWERED;
	}

	public void markSkipped() {
		presentationStatus = PresentationStatus.SKIPPED;
	}

	public void invalidate() {
		presentationStatus = PresentationStatus.INVALIDATED;
	}

	public void reactivate(UUID newRoutingDecisionId) {
		presentationStatus = PresentationStatus.PRESENTED;
		routingDecisionId = newRoutingDecisionId;
	}

	public QuestionReference getQuestionReference() {
		return new QuestionReference(questionId, questionnaireCode, questionnaireVersion);
	}

	public UUID getId() {
		return id;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public int getPresentationSequence() {
		return presentationSequence;
	}

	public UUID getRoutingDecisionId() {
		return routingDecisionId;
	}

	public Instant getPresentedAt() {
		return presentedAt;
	}

	public PresentationStatus getPresentationStatus() {
		return presentationStatus;
	}
}
