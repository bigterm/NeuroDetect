package in.neurodetect.messaging.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.messaging.entity.MessageThreadRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageThreadRepository extends JpaRepository<MessageThreadRecord, UUID> {

	Optional<MessageThreadRecord> findFirstByCaseIdAndThreadTypeAndStatusOrderByCreatedAtDesc(
			UUID caseId, String threadType, String status);

	Optional<MessageThreadRecord> findFirstByCaseIdAndThreadTypeOrderByCreatedAtDesc(
			UUID caseId, String threadType);

	@Query("""
			SELECT t FROM MessageThreadRecord t
			JOIN ThreadParticipantRecord p ON p.threadId = t.id
			WHERE p.userId = :userId AND p.accessRevokedAt IS NULL
			ORDER BY COALESCE(t.lastMessageAt, t.createdAt) DESC
			""")
	Page<MessageThreadRecord> findAuthorizedThreadsForUser(@Param("userId") String userId, Pageable pageable);

	@Query("""
			SELECT t FROM MessageThreadRecord t
			JOIN ThreadParticipantRecord p ON p.threadId = t.id
			WHERE p.userId = :userId AND p.accessRevokedAt IS NULL
			ORDER BY COALESCE(t.lastMessageAt, t.createdAt) DESC
			""")
	List<MessageThreadRecord> findAllAuthorizedThreadsForUser(@Param("userId") String userId);
}
