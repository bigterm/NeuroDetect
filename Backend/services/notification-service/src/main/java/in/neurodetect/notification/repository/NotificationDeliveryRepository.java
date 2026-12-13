package in.neurodetect.notification.repository;

import java.util.UUID;

import in.neurodetect.notification.entity.NotificationDeliveryRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDeliveryRecord, UUID> {}
