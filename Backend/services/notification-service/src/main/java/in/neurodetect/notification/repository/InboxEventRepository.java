package in.neurodetect.notification.repository;

import java.util.UUID;

import in.neurodetect.notification.entity.InboxEventRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboxEventRepository extends JpaRepository<InboxEventRecord, UUID> {
	boolean existsByProducerServiceAndExternalEventId(String producerService, String externalEventId);
}
