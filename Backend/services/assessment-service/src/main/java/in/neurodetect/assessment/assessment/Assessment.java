package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.routing.PolicyStatus;
import in.neurodetect.assessment.routing.QuestionReference;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "assessments")
public class Assessment {

	@Id
	private UUID id;

	@Column(name = "participant_reference")
	private UUID participantReference;

	@Enumerated(EnumType.STRING)
	@Column(name = "respondent_type", nullable = false, length = 30)
	private RespondentType respondentType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 40)
	private AssessmentStatus status;

	@Column(name = "age_months")
	private Integer ageMonths;

	@Column(length = 120)
	private String district;

	@Column(name = "first_concern_age_months")
	private Integer firstConcernAgeMonths;

	@ElementCollection(fetch = FetchType.LAZY)
	@CollectionTable(
			name = "assessment_presenting_concerns",
			joinColumns = @JoinColumn(name = "assessment_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "concern", nullable = false, length = 50)
	private Set<PresentingConcern> presentingConcerns = new HashSet<>();

	@ElementCollection(fetch = FetchType.LAZY)
	@CollectionTable(
			name = "assessment_questionnaire_versions",
			joinColumns = @JoinColumn(name = "assessment_id"))
	@MapKeyColumn(name = "questionnaire_code", length = 100)
	@Column(name = "questionnaire_version", nullable = false)
	private Map<String, Integer> questionnaireVersions = new HashMap<>();

	@Column(name = "pinned_policy_id", nullable = false, length = 100)
	private String pinnedPolicyId;

	@Column(name = "pinned_policy_version", nullable = false)
	private int pinnedPolicyVersion;

	@Enumerated(EnumType.STRING)
	@Column(name = "clinical_policy_status", nullable = false, length = 40)
	private PolicyStatus clinicalPolicyStatus;

	@Column(name = "current_question_id", length = 100)
	private String currentQuestionId;

	@Column(name = "current_questionnaire_code", length = 100)
	private String currentQuestionnaireCode;

	@Column(name = "current_questionnaire_version")
	private Integer currentQuestionnaireVersion;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "submitted_at")
	private Instant submittedAt;

	@Version
	@Column(name = "optimistic_lock_version", nullable = false)
	private Long optimisticLockVersion;

	protected Assessment() {
	}

	private Assessment(
			UUID participantReference,
			String policyId,
			int policyVersion,
			PolicyStatus policyStatus,
			Map<String, Integer> questionnaireVersions) {
		this.id = UUID.randomUUID();
		this.participantReference = participantReference;
		this.respondentType = RespondentType.CAREGIVER;
		this.status = AssessmentStatus.INTAKE_IN_PROGRESS;
		this.pinnedPolicyId = Objects.requireNonNull(policyId, "policyId");
		this.pinnedPolicyVersion = policyVersion;
		this.clinicalPolicyStatus = Objects.requireNonNull(policyStatus, "policyStatus");
		this.questionnaireVersions.putAll(questionnaireVersions);
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	public static Assessment create(
			UUID participantReference,
			String policyId,
			int policyVersion,
			PolicyStatus policyStatus,
			Map<String, Integer> questionnaireVersions) {
		return new Assessment(participantReference, policyId, policyVersion, policyStatus, questionnaireVersions);
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		Instant now = Instant.now();
		if (createdAt == null) {
			createdAt = now;
		}
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}

	public void saveIntake(
			int ageMonths,
			String district,
			int firstConcernAgeMonths,
			Set<PresentingConcern> concerns) {
		this.ageMonths = ageMonths;
		this.district = district;
		this.firstConcernAgeMonths = firstConcernAgeMonths;
		this.presentingConcerns.clear();
		this.presentingConcerns.addAll(concerns);
	}

	public void selectQuestion(QuestionReference reference) {
		this.currentQuestionId = reference.questionId();
		this.currentQuestionnaireCode = reference.questionnaireCode();
		this.currentQuestionnaireVersion = reference.questionnaireVersion();
		touch();
	}

	public void clearCurrentQuestion() {
		this.currentQuestionId = null;
		this.currentQuestionnaireCode = null;
		this.currentQuestionnaireVersion = null;
		touch();
	}

	public void changeStatus(AssessmentStatus newStatus) {
		this.status = Objects.requireNonNull(newStatus, "newStatus");
		touch();
	}

	public void markSubmitted(Instant submittedAt) {
		this.status = AssessmentStatus.SUBMITTED;
		this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
		clearCurrentQuestion();
	}

	public void touch() {
		this.updatedAt = Instant.now();
	}

	public QuestionReference getCurrentQuestionReference() {
		if (currentQuestionId == null) {
			return null;
		}
		return new QuestionReference(
				currentQuestionId,
				currentQuestionnaireCode,
				currentQuestionnaireVersion);
	}

	public UUID getId() {
		return id;
	}

	public UUID getParticipantReference() {
		return participantReference;
	}

	public RespondentType getRespondentType() {
		return respondentType;
	}

	public AssessmentStatus getStatus() {
		return status;
	}

	public Integer getAgeMonths() {
		return ageMonths;
	}

	public String getDistrict() {
		return district;
	}

	public Integer getFirstConcernAgeMonths() {
		return firstConcernAgeMonths;
	}

	public Set<PresentingConcern> getPresentingConcerns() {
		return Set.copyOf(presentingConcerns);
	}

	public Map<String, Integer> getQuestionnaireVersions() {
		return Map.copyOf(questionnaireVersions);
	}

	public String getPinnedPolicyId() {
		return pinnedPolicyId;
	}

	public int getPinnedPolicyVersion() {
		return pinnedPolicyVersion;
	}

	public PolicyStatus getClinicalPolicyStatus() {
		return clinicalPolicyStatus;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getSubmittedAt() {
		return submittedAt;
	}

	public long getOptimisticLockVersion() {
		return optimisticLockVersion == null ? 0L : optimisticLockVersion;
	}
}
