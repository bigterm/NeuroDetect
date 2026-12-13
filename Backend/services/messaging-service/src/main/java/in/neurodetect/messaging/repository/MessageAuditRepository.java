package in.neurodetect.messaging.repository;

import java.util.UUID;

import in.neurodetect.messaging.entity.MessageAuditRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageAuditRepository extends JpaRepository<MessageAuditRecord, UUID> {}
