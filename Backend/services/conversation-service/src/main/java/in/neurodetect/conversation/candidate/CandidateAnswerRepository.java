package in.neurodetect.conversation.candidate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface CandidateAnswerRepository extends JpaRepository<CandidateAnswer, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from CandidateAnswer c where c.id = :id")
	Optional<CandidateAnswer> findByIdForUpdate(@Param("id") UUID id);

	Optional<CandidateAnswer> findByConversationIdAndStatus(UUID conversationId, CandidateAnswerStatus status);

	List<CandidateAnswer> findAllByConversationIdAndStatus(UUID conversationId, CandidateAnswerStatus status);

	@Query("select c from CandidateAnswer c where c.conversationId = :conversationId and c.status = 'PENDING_CONFIRMATION' order by c.createdAt desc")
	List<CandidateAnswer> findPendingCandidates(@Param("conversationId") UUID conversationId);
}
