package in.neurodetect.questionbank.question;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, UUID> {

	Page<Question> findByQuestionnaireVersion_IdAndClinicalReviewStatus(
			UUID questionnaireVersionId,
			ClinicalReviewStatus clinicalReviewStatus,
			Pageable pageable);

	Page<Question> findByQuestionnaireVersion_Id(UUID questionnaireVersionId, Pageable pageable);

	List<Question> findByQuestionnaireVersion_IdOrderByDisplayOrder(UUID questionnaireVersionId);

	Optional<Question> findByQuestionnaireVersion_IdAndCanonicalQuestionIdAndClinicalReviewStatus(
			UUID questionnaireVersionId,
			String canonicalQuestionId,
			ClinicalReviewStatus clinicalReviewStatus);

	long countByQuestionnaireVersion_Id(UUID questionnaireVersionId);

	@Query("""
			select question
			from Question question
			join fetch question.questionnaireVersion version
			join fetch version.questionnaire questionnaire
			where question.canonicalQuestionId = :canonicalQuestionId
			  and question.clinicalReviewStatus = :reviewStatus
			  and version.status = :versionStatus
			""")
	List<Question> findPublishedByCanonicalQuestionId(
			@Param("canonicalQuestionId") String canonicalQuestionId,
			@Param("reviewStatus") ClinicalReviewStatus reviewStatus,
			@Param("versionStatus") QuestionnaireVersionStatus versionStatus);
}
