package in.neurodetect.questionbank.question;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "question_options")
public class QuestionOption {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "question_id", nullable = false)
	private Question question;

	@Column(name = "stable_option_code", nullable = false, length = 50)
	private String stableOptionCode;

	@Column(name = "display_order", nullable = false)
	private int displayOrder;

	@Column(name = "answer_value", nullable = false, length = 50)
	private String answerValue;

	@Column(name = "scoring_weight", nullable = false)
	private int scoringWeight = 0;

	@Column(name = "signal_category", nullable = false, length = 30)
	private String signalCategory = "CONTEXT_MEDICAL";

	@Column(name = "is_uncertain", nullable = false)
	private boolean uncertain = false;

	@Column(name = "is_not_applicable", nullable = false)
	private boolean notApplicable = false;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "option", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
	private List<QuestionOptionLocalization> localizations = new ArrayList<>();

	protected QuestionOption() {
	}

	public QuestionOption(
			Question question,
			String stableOptionCode,
			int displayOrder,
			String answerValue,
			int scoringWeight) {
		this.id = UUID.randomUUID();
		this.question = Objects.requireNonNull(question, "question");
		this.stableOptionCode = Objects.requireNonNull(stableOptionCode, "stableOptionCode");
		this.displayOrder = displayOrder;
		this.answerValue = answerValue != null ? answerValue : stableOptionCode;
		this.scoringWeight = scoringWeight;
		this.createdAt = Instant.now();
	}

	@PrePersist
	void onCreate() {
		if (id == null) {
			id = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
	}

	public UUID getId() {
		return id;
	}

	public Question getQuestion() {
		return question;
	}

	public String getStableOptionCode() {
		return stableOptionCode;
	}

	public void setStableOptionCode(String stableOptionCode) {
		this.stableOptionCode = stableOptionCode;
	}

	public int getDisplayOrder() {
		return displayOrder;
	}

	public void setDisplayOrder(int displayOrder) {
		this.displayOrder = displayOrder;
	}

	public String getAnswerValue() {
		return answerValue;
	}

	public void setAnswerValue(String answerValue) {
		this.answerValue = answerValue;
	}

	public int getScoringWeight() {
		return scoringWeight;
	}

	public void setScoringWeight(int scoringWeight) {
		this.scoringWeight = scoringWeight;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public List<QuestionOptionLocalization> getLocalizations() {
		return localizations;
	}

	public String getSignalCategory() {
		return signalCategory != null ? signalCategory : "CONTEXT_MEDICAL";
	}

	public void setSignalCategory(String signalCategory) {
		this.signalCategory = signalCategory != null ? signalCategory : "CONTEXT_MEDICAL";
	}

	public boolean isUncertain() {
		return uncertain;
	}

	public void setUncertain(boolean uncertain) {
		this.uncertain = uncertain;
	}

	public boolean isNotApplicable() {
		return notApplicable;
	}

	public void setNotApplicable(boolean notApplicable) {
		this.notApplicable = notApplicable;
	}
}
