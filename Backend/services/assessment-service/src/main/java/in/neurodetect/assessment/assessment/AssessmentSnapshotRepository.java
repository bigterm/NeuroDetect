package in.neurodetect.assessment.assessment;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentSnapshotRepository extends JpaRepository<AssessmentSnapshot, UUID> {

	Optional<AssessmentSnapshot> findByAssessmentId(UUID assessmentId);
}
