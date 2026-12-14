package in.neurodetect.aimodel.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ModelAuditEventRepository extends JpaRepository<ModelAuditEvent, UUID> {
	List<ModelAuditEvent> findTop50ByOrderByCreatedAtDesc();
}
