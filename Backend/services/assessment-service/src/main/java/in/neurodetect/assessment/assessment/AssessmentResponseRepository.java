package in.neurodetect.assessment.assessment;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentResponseRepository extends JpaRepository<AssessmentResponse, UUID> {

	List<AssessmentResponse> findByAssessmentIdAndRecordStatusOrderByAnsweredAtAscRevisionNumberAsc(
			UUID assessmentId,
			ResponseRecordStatus recordStatus);

	List<AssessmentResponse> findByAssessmentIdOrderByAnsweredAtAscRevisionNumberAsc(UUID assessmentId);

	List<AssessmentResponse> findByAssessmentIdAndRecordStatusAndAnsweredAtAfterOrderByAnsweredAtAsc(
			UUID assessmentId,
			ResponseRecordStatus recordStatus,
			Instant answeredAt);

	Optional<AssessmentResponse> findByAssessmentIdAndIdempotencyKey(UUID assessmentId, String idempotencyKey);

	Optional<AssessmentResponse> findByAssessmentIdAndAnswerIdAndRecordStatus(
			UUID assessmentId,
			UUID answerId,
			ResponseRecordStatus recordStatus);

	Optional<AssessmentResponse> findFirstByAssessmentIdAndQuestionIdAndRecordStatus(
			UUID assessmentId,
			String questionId,
			ResponseRecordStatus recordStatus);

	long countByAssessmentIdAndRecordStatus(UUID assessmentId, ResponseRecordStatus recordStatus);
}
