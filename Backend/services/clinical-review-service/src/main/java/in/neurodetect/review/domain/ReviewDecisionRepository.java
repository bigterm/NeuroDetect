package in.neurodetect.review.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewDecisionRepository extends JpaRepository<ReviewDecisionRecord, UUID> {

	List<ReviewDecisionRecord> findByReviewIdOrderByCreatedAtAsc(UUID reviewId);
}
