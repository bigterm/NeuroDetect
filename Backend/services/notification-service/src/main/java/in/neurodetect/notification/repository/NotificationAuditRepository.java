package in.neurodetect.notification.repository;

import java.util.UUID;

import in.neurodetect.notification.entity.NotificationAuditRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAuditRepository extends JpaRepository<NotificationAuditRecord, UUID> {}
