package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoutingDecisionRepository extends JpaRepository<RoutingDecision, UUID> {

	List<RoutingDecision> findByAssessmentIdOrderByDecisionSequence(UUID assessmentId);

	Optional<RoutingDecision> findFirstByAssessmentIdOrderByDecisionSequenceDesc(UUID assessmentId);

	@Query("select coalesce(max(decision.decisionSequence), 0) from RoutingDecision decision "
			+ "where decision.assessmentId = :assessmentId")
	int findMaximumSequence(@Param("assessmentId") UUID assessmentId);
}
