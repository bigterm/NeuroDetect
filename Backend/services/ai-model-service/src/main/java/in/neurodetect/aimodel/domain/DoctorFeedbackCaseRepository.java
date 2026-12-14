package in.neurodetect.aimodel.domain;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DoctorFeedbackCaseRepository extends JpaRepository<DoctorFeedbackCase, UUID> {
	List<DoctorFeedbackCase> findAllByOrderByCreatedAtDesc();
	List<DoctorFeedbackCase> findByTrainingConsentGrantedTrueAndIncludedInDatasetIdIsNullOrderByCreatedAtAsc();
	long countByDoctorVerdict(String doctorVerdict);
	long countByTrainingConsentGrantedTrueAndIncludedInDatasetIdIsNull();
}
