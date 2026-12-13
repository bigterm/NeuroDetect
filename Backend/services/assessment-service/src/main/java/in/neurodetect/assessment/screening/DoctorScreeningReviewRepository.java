package in.neurodetect.assessment.screening;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DoctorScreeningReviewRepository extends JpaRepository<DoctorScreeningReview, UUID> {

	List<DoctorScreeningReview> findBySession_IdOrderByReviewedAtDesc(UUID sessionId);
}
