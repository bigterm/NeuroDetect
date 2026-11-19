package in.neurodetect.questionbank.questionnaire;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "questionnaires")
public class Questionnaire {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 64)
	private String code;

	@Column(nullable = false, length = 200)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private QuestionnaireCategory category;

	@Enumerated(EnumType.STRING)
	@Column(name = "respondent_type", nullable = false, length = 30)
	private RespondentType respondentType;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Questionnaire() {
	}

	private Questionnaire(String code, String name, QuestionnaireCategory category, RespondentType respondentType) {
		this.id = UUID.randomUUID();
		this.code = Objects.requireNonNull(code, "code");
		this.name = Objects.requireNonNull(name, "name");
		this.category = Objects.requireNonNull(category, "category");
		this.respondentType = Objects.requireNonNull(respondentType, "respondentType");
	}

	public static Questionnaire create(
			String code,
			String name,
			QuestionnaireCategory category,
			RespondentType respondentType) {
		return new Questionnaire(code, name, category, respondentType);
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

	public UUID getId() {
		return id;
	}

	public String getCode() {
		return code;
	}

	public String getName() {
		return name;
	}

	public QuestionnaireCategory getCategory() {
		return category;
	}

	public RespondentType getRespondentType() {
		return respondentType;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
