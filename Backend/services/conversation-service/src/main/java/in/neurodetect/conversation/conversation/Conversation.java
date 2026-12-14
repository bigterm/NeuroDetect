package in.neurodetect.conversation.conversation;

import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "conversations")
public class Conversation {

	@Id
	private UUID id;

	@Column(name = "assessment_id")
	private UUID assessmentId;

	@Column(name = "participant_reference")
	private UUID participantReference;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private ConversationStatus status;

	@Column(name = "preferred_language", nullable = false, length = 12)
	private String preferredLanguage;

	@Enumerated(EnumType.STRING)
	@Column(name = "interaction_mode", nullable = false, length = 20)
	private InteractionMode interactionMode = InteractionMode.TEXT_AND_AUDIO;

	@Column(name = "assessment_status", length = 40)
	private String assessmentStatus;

	@Column(name = "assessment_version")
	private Long assessmentVersion;

	@Column(name = "draft_age_months")
	private Integer draftAgeMonths;

	@Column(name = "draft_district", length = 120)
	private String draftDistrict;

	@Column(name = "draft_first_concern_age_months")
	private Integer draftFirstConcernAgeMonths;

	@Column(name = "draft_presenting_concerns", columnDefinition = "text")
	private String draftPresentingConcerns;

	@Column(name = "active_interaction_id")
	private UUID activeInteractionId;

	@Column(name = "active_candidate_id")
	private UUID activeCandidateId;

	@Column(name = "submission_reference")
	private UUID submissionReference;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "last_message_at")
	private Instant lastMessageAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Conversation() {
	}

	public static Conversation initializing(UUID participantReference, String language, Instant now) {
		return initializing(participantReference, language, InteractionMode.TEXT_AND_AUDIO, now);
	}

	public static Conversation initializing(
			UUID participantReference,
			String language,
			InteractionMode interactionMode,
			Instant now) {
		Conversation conversation = new Conversation();
		conversation.id = UUID.randomUUID();
		conversation.participantReference = participantReference;
		conversation.status = ConversationStatus.INITIALIZING;
		conversation.preferredLanguage = language;
		conversation.interactionMode = interactionMode != null ? interactionMode : InteractionMode.TEXT_AND_AUDIO;
		conversation.createdAt = now;
		conversation.updatedAt = now;
		return conversation;
	}

	public void updatePreferences(String language, InteractionMode mode, Instant now) {
		if (language != null && !language.isBlank()) {
			this.preferredLanguage = language;
		}
		if (mode != null) {
			this.interactionMode = mode;
		}
		this.updatedAt = now;
	}

	public void beginInteraction(UUID interactionId, Instant now) {
		this.activeInteractionId = interactionId;
		this.updatedAt = now;
	}

	public void finishInteraction(UUID interactionId, Instant now) {
		if (interactionId.equals(activeInteractionId)) {
			activeInteractionId = null;
		}
		updatedAt = now;
	}

	public void linkAssessment(UUID assessmentId, String assessmentStatus, long assessmentVersion, Instant now) {
		this.assessmentId = assessmentId;
		this.assessmentStatus = assessmentStatus;
		this.assessmentVersion = assessmentVersion;
		this.status = statusFromAssessment(assessmentStatus);
		this.updatedAt = now;
	}

	public void synchronizeAssessment(String assessmentStatus, long assessmentVersion, Instant now) {
		this.assessmentStatus = assessmentStatus;
		this.assessmentVersion = assessmentVersion;
		this.status = statusFromAssessment(assessmentStatus);
		this.updatedAt = now;
	}

	public void complete(UUID submissionReference, long assessmentVersion, Instant now) {
		this.submissionReference = submissionReference;
		this.assessmentStatus = "SUBMITTED";
		this.assessmentVersion = assessmentVersion;
		this.status = ConversationStatus.COMPLETED;
		this.completedAt = now;
		this.updatedAt = now;
	}

	public void close(Instant now) {
		this.status = ConversationStatus.CLOSED;
		this.updatedAt = now;
	}

	public void recordMessage(Instant now) {
		this.lastMessageAt = now;
		this.updatedAt = now;
	}

	public void setDraftAgeMonths(Integer value, Instant now) {
		draftAgeMonths = value;
		updatedAt = now;
	}

	public void setDraftDistrict(String value, Instant now) {
		draftDistrict = value;
		updatedAt = now;
	}

	public void setDraftFirstConcernAgeMonths(Integer value, Instant now) {
		draftFirstConcernAgeMonths = value;
		updatedAt = now;
	}

	public void setDraftPresentingConcerns(Set<String> concerns, Instant now) {
		draftPresentingConcerns = String.join(",", new TreeSet<>(concerns));
		updatedAt = now;
	}

	public void clearDraft(Instant now) {
		draftAgeMonths = null;
		draftDistrict = null;
		draftFirstConcernAgeMonths = null;
		draftPresentingConcerns = null;
		updatedAt = now;
	}

	public boolean hasCompleteDraft() {
		return draftAgeMonths != null
				&& draftDistrict != null
				&& draftFirstConcernAgeMonths != null
				&& !draftConcerns().isEmpty();
	}

	public Set<String> draftConcerns() {
		if (draftPresentingConcerns == null || draftPresentingConcerns.isBlank()) {
			return Set.of();
		}
		return Arrays.stream(draftPresentingConcerns.split(","))
				.collect(Collectors.toUnmodifiableSet());
	}

	private ConversationStatus statusFromAssessment(String value) {
		return switch (value) {
			case "PAUSED" -> ConversationStatus.PAUSED;
			case "SUBMITTED" -> ConversationStatus.COMPLETED;
			default -> ConversationStatus.ACTIVE;
		};
	}

	public void setActiveCandidateId(UUID candidateId, Instant now) {
		this.activeCandidateId = candidateId;
		this.updatedAt = now;
	}

	public void clearActiveCandidate(Instant now) {
		this.activeCandidateId = null;
		this.updatedAt = now;
	}

	public UUID getId() { return id; }
	public UUID getAssessmentId() { return assessmentId; }
	public UUID getParticipantReference() { return participantReference; }
	public ConversationStatus getStatus() { return status; }
	public String getPreferredLanguage() { return preferredLanguage; }
	public InteractionMode getInteractionMode() {
		return interactionMode != null ? interactionMode : InteractionMode.TEXT_AND_AUDIO;
	}
	public String getAssessmentStatus() { return assessmentStatus; }
	public Long getAssessmentVersion() { return assessmentVersion; }
	public Integer getDraftAgeMonths() { return draftAgeMonths; }
	public String getDraftDistrict() { return draftDistrict; }
	public Integer getDraftFirstConcernAgeMonths() { return draftFirstConcernAgeMonths; }
	public UUID getActiveInteractionId() { return activeInteractionId; }
	public UUID getActiveCandidateId() { return activeCandidateId; }
	public UUID getSubmissionReference() { return submissionReference; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
	public Instant getLastMessageAt() { return lastMessageAt; }
	public Instant getCompletedAt() { return completedAt; }
	public long getVersion() { return version; }
}
