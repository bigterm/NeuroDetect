package in.neurodetect.questionbank.question;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "question_option_localizations")
public class QuestionOptionLocalization {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "option_id", nullable = false)
	private QuestionOption option;

	@Column(name = "language_code", nullable = false, length = 12)
	private String languageCode;

	@Column(name = "display_label", nullable = false)
	private String displayLabel;

	@Column(name = "voice_readable_label")
	private String voiceReadableLabel;

	@Column(name = "approval_status", nullable = false, length = 30)
	private String approvalStatus = "APPROVED";

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected QuestionOptionLocalization() {
	}

	public QuestionOptionLocalization(
			QuestionOption option,
			String languageCode,
			String displayLabel,
			String voiceReadableLabel,
			String approvalStatus) {
		this.id = UUID.randomUUID();
		this.option = Objects.requireNonNull(option, "option");
		this.languageCode = Objects.requireNonNull(languageCode, "languageCode");
		this.displayLabel = Objects.requireNonNull(displayLabel, "displayLabel");
		this.voiceReadableLabel = voiceReadableLabel;
		this.approvalStatus = approvalStatus != null ? approvalStatus : "APPROVED";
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

	public QuestionOption getOption() {
		return option;
	}

	public String getLanguageCode() {
		return languageCode;
	}

	public String getDisplayLabel() {
		return displayLabel;
	}

	public void setDisplayLabel(String displayLabel) {
		this.displayLabel = displayLabel;
	}

	public String getVoiceReadableLabel() {
		return voiceReadableLabel;
	}

	public void setVoiceReadableLabel(String voiceReadableLabel) {
		this.voiceReadableLabel = voiceReadableLabel;
	}

	public String getApprovalStatus() {
		return approvalStatus;
	}

	public void setApprovalStatus(String approvalStatus) {
		this.approvalStatus = approvalStatus;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
