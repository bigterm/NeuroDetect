package in.neurodetect.notification.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.notification.entity.NotificationPreferenceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreferenceRecord, UUID> {
	List<NotificationPreferenceRecord> findByUserId(String userId);
	Optional<NotificationPreferenceRecord> findByUserIdAndNotificationTypeAndChannel(
			String userId, String notificationType, String channel);
}
