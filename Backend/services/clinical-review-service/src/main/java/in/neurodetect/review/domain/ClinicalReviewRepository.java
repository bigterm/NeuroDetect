package in.neurodetect.review.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicalReviewRepository extends JpaRepository<ClinicalReviewRecord, UUID> {

	Optional<ClinicalReviewRecord> findByCaseId(UUID caseId);

	List<ClinicalReviewRecord> findByDoctorReferenceOrderByUpdatedAtDesc(String doctorReference);
}
