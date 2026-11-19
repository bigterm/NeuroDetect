package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentStateHistoryRepository extends JpaRepository<AssessmentStateHistory, UUID> {

	List<AssessmentStateHistory> findByAssessmentIdOrderByTransitionSequence(UUID assessmentId);

	@Query("select coalesce(max(history.transitionSequence), 0) from AssessmentStateHistory history "
			+ "where history.assessmentId = :assessmentId")
	int findMaximumSequence(@Param("assessmentId") UUID assessmentId);
}
