package in.neurodetect.conversation.conversation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

	Optional<Conversation> findByAssessmentId(UUID assessmentId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select conversation from Conversation conversation where conversation.id = :id")
	Optional<Conversation> findByIdForUpdate(@Param("id") UUID id);
}
