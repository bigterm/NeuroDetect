package in.neurodetect.review.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "review_notes")
public class ReviewNoteRecord implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "review_id", nullable = false)
	private UUID reviewId;

	@Column(name = "author_reference", nullable = false, length = 128)
	private String authorReference;

	@Column(name = "note_text", nullable = false, columnDefinition = "text")
	private String noteText;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Transient
	private boolean isNewEntity = false;

	protected ReviewNoteRecord() {
	}

	public ReviewNoteRecord(
			UUID id,
			UUID reviewId,
			String authorReference,
			String noteText,
			Instant createdAt,
			Instant updatedAt) {
		this.id = id;
		this.reviewId = reviewId;
		this.authorReference = authorReference;
		this.noteText = noteText;
		this.createdAt = createdAt;
		this.updatedAt = updatedAt;
		this.isNewEntity = true;
	}

	@Override
	public UUID getId() {
		return id;
	}

	@Override
	public boolean isNew() {
		return isNewEntity;
	}

	public UUID getReviewId() {
		return reviewId;
	}

	public String getAuthorReference() {
		return authorReference;
	}

	public String getNoteText() {
		return noteText;
	}

	public void setNoteText(String noteText) {
		this.noteText = noteText;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}
}
