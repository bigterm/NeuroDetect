package in.neurodetect.assessment.assessment;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select assessment from Assessment assessment where assessment.id = :id")
	Optional<Assessment> findByIdForUpdate(@Param("id") UUID id);

	java.util.List<Assessment> findByParticipantReferenceOrderByCreatedAtDesc(UUID participantReference);

	Optional<Assessment> findFirstByParticipantReferenceAndStatusInOrderByCreatedAtDesc(
			UUID participantReference,
			java.util.Collection<AssessmentStatus> statuses);
}
