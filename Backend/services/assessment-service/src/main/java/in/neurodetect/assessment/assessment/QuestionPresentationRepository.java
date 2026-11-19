package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionPresentationRepository extends JpaRepository<QuestionPresentation, UUID> {

	Optional<QuestionPresentation> findByAssessmentIdAndQuestionIdAndQuestionnaireCodeAndQuestionnaireVersion(
			UUID assessmentId,
			String questionId,
			String questionnaireCode,
			int questionnaireVersion);

	List<QuestionPresentation> findByAssessmentIdOrderByPresentationSequence(UUID assessmentId);

	@Query("select coalesce(max(presentation.presentationSequence), 0) from QuestionPresentation presentation "
			+ "where presentation.assessmentId = :assessmentId")
	int findMaximumSequence(@Param("assessmentId") UUID assessmentId);
}
