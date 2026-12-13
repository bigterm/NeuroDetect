package in.neurodetect.messaging.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.messaging.entity.ThreadParticipantRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ThreadParticipantRepository extends JpaRepository<ThreadParticipantRecord, UUID> {
	List<ThreadParticipantRecord> findByThreadId(UUID threadId);
	Optional<ThreadParticipantRecord> findByThreadIdAndUserId(UUID threadId, String userId);
	List<ThreadParticipantRecord> findByUserIdAndAccessRevokedAtIsNull(String userId);
}
