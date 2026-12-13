package in.neurodetect.conversation.interaction;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ConversationInteractionRepository extends JpaRepository<ConversationInteraction, UUID> {
	Optional<ConversationInteraction> findByClientRequestId(String clientRequestId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select interaction from ConversationInteraction interaction where interaction.id = :id")
	Optional<ConversationInteraction> findByIdForUpdate(@Param("id") UUID id);
}
