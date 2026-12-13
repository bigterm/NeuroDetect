package in.neurodetect.review.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewNoteRepository extends JpaRepository<ReviewNoteRecord, UUID> {

	Optional<ReviewNoteRecord> findTopByReviewIdOrderByUpdatedAtDesc(UUID reviewId);

	List<ReviewNoteRecord> findByReviewIdOrderByCreatedAtAsc(UUID reviewId);
}
