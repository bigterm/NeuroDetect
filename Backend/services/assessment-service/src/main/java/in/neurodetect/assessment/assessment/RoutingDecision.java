package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.UUID;

import in.neurodetect.assessment.routing.DecisionType;
import in.neurodetect.assessment.routing.QuestionReference;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "routing_decisions")
public class RoutingDecision {

	@Id
	private UUID id;

	@Column(name = "assessment_id", nullable = false)
	private UUID assessmentId;

	@Column(name = "decision_sequence", nullable = false)
	private int decisionSequence;

	@Column(name = "policy_id", nullable = false, length = 100)
	private String policyId;

	@Column(name = "policy_version", nullable = false)
	private int policyVersion;

	@Enumerated(EnumType.STRING)
	@Column(name = "decision_type", nullable = false, length = 50)
	private DecisionType decisionType;

	@Column(name = "selected_question_id", length = 100)
	private String selectedQuestionId;

	@Column(name = "selected_questionnaire_code", length = 100)
	private String selectedQuestionnaireCode;

	@Column(name = "selected_questionnaire_version")
	private Integer selectedQuestionnaireVersion;

	@Column(name = "triggering_answer_reference")
	private UUID triggeringAnswerReference;

	@Column(name = "explanation_code", nullable = false, length = 100)
	private String explanationCode;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected RoutingDecision() {
	}

	public static RoutingDecision create(
			UUID assessmentId,
			int sequence,
			String policyId,
			int policyVersion,
			DecisionType decisionType,
			QuestionReference selectedQuestion,
			UUID triggeringAnswerReference,
			String explanationCode,
			Instant createdAt) {
		RoutingDecision decision = new RoutingDecision();
		decision.id = UUID.randomUUID();
		decision.assessmentId = assessmentId;
		decision.decisionSequence = sequence;
		decision.policyId = policyId;
		decision.policyVersion = policyVersion;
		decision.decisionType = decisionType;
		if (selectedQuestion != null) {
			decision.selectedQuestionId = selectedQuestion.questionId();
			decision.selectedQuestionnaireCode = selectedQuestion.questionnaireCode();
			decision.selectedQuestionnaireVersion = selectedQuestion.questionnaireVersion();
		}
		decision.triggeringAnswerReference = triggeringAnswerReference;
		decision.explanationCode = explanationCode;
		decision.createdAt = createdAt;
		return decision;
	}

	public QuestionReference getSelectedQuestionReference() {
		if (selectedQuestionId == null) {
			return null;
		}
		return new QuestionReference(
				selectedQuestionId,
				selectedQuestionnaireCode,
				selectedQuestionnaireVersion);
	}

	public UUID getId() {
		return id;
	}

	public UUID getAssessmentId() {
		return assessmentId;
	}

	public int getDecisionSequence() {
		return decisionSequence;
	}

	public String getPolicyId() {
		return policyId;
	}

	public int getPolicyVersion() {
		return policyVersion;
	}

	public DecisionType getDecisionType() {
		return decisionType;
	}

	public UUID getTriggeringAnswerReference() {
		return triggeringAnswerReference;
	}

	public String getExplanationCode() {
		return explanationCode;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
