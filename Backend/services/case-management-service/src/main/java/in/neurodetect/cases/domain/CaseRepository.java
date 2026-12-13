package in.neurodetect.cases.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CaseRepository extends JpaRepository<CaseRecord, UUID>, JpaSpecificationExecutor<CaseRecord> {

	Optional<CaseRecord> findByAssessmentId(UUID assessmentId);

	Optional<CaseRecord> findByCaseReference(String caseReference);

	List<CaseRecord> findByChildReferenceInOrderByCreatedAtDesc(Collection<UUID> childReferences);

	Page<CaseRecord> findByChildReferenceIn(Collection<UUID> childReferences, Pageable pageable);

	List<CaseRecord> findByCaregiverReferenceOrderByCreatedAtDesc(String caregiverReference);
}
