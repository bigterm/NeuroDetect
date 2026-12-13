package in.neurodetect.conversation.message;

import java.util.UUID;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

	Page<ChatMessage> findByConversationIdOrderBySequenceNumberAsc(UUID conversationId, Pageable pageable);

	@Query("select coalesce(max(message.sequenceNumber), 0) from ChatMessage message where message.conversationId = :conversationId")
	long findMaximumSequence(@Param("conversationId") UUID conversationId);

	boolean existsByInteractionIdAndRoleAndMessageType(
			UUID interactionId,
			MessageRole role,
			MessageType messageType);

	Optional<ChatMessage> findFirstByInteractionIdAndRoleAndMessageType(
			UUID interactionId,
			MessageRole role,
			MessageType messageType);

	Optional<ChatMessage> findFirstByConversationIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersionAndRoleOrderBySequenceNumberDesc(
			UUID conversationId,
			String questionId,
			String questionnaireCode,
			Integer questionnaireVersion,
			MessageRole role);
}
