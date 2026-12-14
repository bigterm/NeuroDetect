package in.neurodetect.aimodel.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingJobRepository extends JpaRepository<TrainingJob, UUID> {
	List<TrainingJob> findAllByOrderByStartedAtDesc();
	long countByStatusIn(List<String> statuses);
}
