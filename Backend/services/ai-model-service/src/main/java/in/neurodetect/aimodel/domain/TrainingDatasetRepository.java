package in.neurodetect.aimodel.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingDatasetRepository extends JpaRepository<TrainingDataset, UUID> {
	List<TrainingDataset> findAllByOrderByCreatedAtDesc();
}
