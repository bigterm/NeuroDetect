package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.assessment.routing.DomainCode;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentDomainCoverageRepository extends JpaRepository<AssessmentDomainCoverage, UUID> {

	Optional<AssessmentDomainCoverage> findByAssessmentIdAndDomainCode(UUID assessmentId, DomainCode domainCode);

	List<AssessmentDomainCoverage> findByAssessmentIdOrderByDomainCode(UUID assessmentId);
}
