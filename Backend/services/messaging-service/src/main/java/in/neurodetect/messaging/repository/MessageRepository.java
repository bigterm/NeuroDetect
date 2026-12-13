package in.neurodetect.messaging.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.messaging.entity.MessageRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<MessageRecord, UUID> {

	Page<MessageRecord> findByThreadIdOrderByCreatedAtAsc(UUID threadId, Pageable pageable);

	Optional<MessageRecord> findByThreadIdAndSenderUserIdAndClientMessageId(
			UUID threadId, String senderUserId, String clientMessageId);

	Optional<MessageRecord> findFirstByThreadIdOrderByCreatedAtDesc(UUID threadId);

	long countByThreadIdAndSenderUserIdNotAndCreatedAtAfter(UUID threadId, String userId, Instant after);

	long countByThreadIdAndSenderUserIdNot(UUID threadId, String userId);
}
