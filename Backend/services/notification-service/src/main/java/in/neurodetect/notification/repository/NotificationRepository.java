package in.neurodetect.notification.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.notification.entity.NotificationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationRecord, UUID> {

	Optional<NotificationRecord> findByIdAndRecipientUserId(UUID id, String recipientUserId);

	long countByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNull(String recipientUserId);

	boolean existsByRecipientUserIdAndSourceServiceAndSourceEventIdAndNotificationType(
			String recipientUserId, String sourceService, String sourceEventId, String notificationType);

	Page<NotificationRecord> findByRecipientUserIdAndArchivedAtIsNullOrderByCreatedAtDesc(
			String recipientUserId, Pageable pageable);

	Page<NotificationRecord> findByRecipientUserIdAndReadAtIsNullAndArchivedAtIsNullOrderByCreatedAtDesc(
			String recipientUserId, Pageable pageable);

	Page<NotificationRecord> findByRecipientUserIdAndReadAtIsNotNullAndArchivedAtIsNullOrderByCreatedAtDesc(
			String recipientUserId, Pageable pageable);

	Page<NotificationRecord> findByRecipientUserIdAndArchivedAtIsNotNullOrderByCreatedAtDesc(
			String recipientUserId, Pageable pageable);

	@Modifying
	@Query("UPDATE NotificationRecord n SET n.readAt = :now WHERE n.recipientUserId = :userId AND n.readAt IS NULL AND n.archivedAt IS NULL")
	int markAllReadForUser(@Param("userId") String userId, @Param("now") Instant now);
}
