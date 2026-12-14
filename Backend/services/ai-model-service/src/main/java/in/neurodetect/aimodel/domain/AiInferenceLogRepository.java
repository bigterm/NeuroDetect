package in.neurodetect.aimodel.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiInferenceLogRepository extends JpaRepository<AiInferenceLog, UUID> {
	List<AiInferenceLog> findTop30ByOrderByCreatedAtDesc();
}
