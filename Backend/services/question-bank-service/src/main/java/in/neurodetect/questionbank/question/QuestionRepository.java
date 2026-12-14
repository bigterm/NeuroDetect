package in.neurodetect.questionbank.question;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, UUID>, JpaSpecificationExecutor<Question> {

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

	@Query("""
			select q from Question q
			where q.questionnaireVersion.id = :versionId
			  and (q.canonicalQuestionId = :id or q.canonicalAlias = :id or q.canonicalQuestionId = :altId or q.canonicalAlias = :altId)
			  and q.clinicalReviewStatus = :reviewStatus
			""")
	Optional<Question> findVersionedQuestionByAnyId(
			@Param("versionId") UUID versionId,
			@Param("id") String id,
			@Param("altId") String altId,
			@Param("reviewStatus") ClinicalReviewStatus reviewStatus);

	long countByQuestionnaireVersion_Id(UUID questionnaireVersionId);

	long countByQuestionnaireVersion_StatusNot(QuestionnaireVersionStatus status);

	long countByQuestionnaireVersion_Questionnaire_Category(QuestionnaireCategory category);

	long countByQuestionnaireVersion_Questionnaire_CategoryAndQuestionnaireVersion_StatusNot(
			QuestionnaireCategory category,
			QuestionnaireVersionStatus status);

	long countByStatus(String status);

	long countByStatusAndQuestionnaireVersion_StatusNot(String status, QuestionnaireVersionStatus versionStatus);

	@Query("""
			select q
			from Question q
			join fetch q.questionnaireVersion v
			join fetch v.questionnaire qn
			where v.status = :versionStatus
			  and q.clinicalReviewStatus = :reviewStatus
			  and (q.status is null or q.status = 'PUBLISHED')
			order by qn.category asc, q.displayOrder asc
			""")
	List<Question> findActivePublishedAdaptivePool(
			@Param("versionStatus") QuestionnaireVersionStatus versionStatus,
			@Param("reviewStatus") ClinicalReviewStatus reviewStatus);

	@Query("""
			select question
			from Question question
			join fetch question.questionnaireVersion version
			join fetch version.questionnaire questionnaire
			where (question.canonicalQuestionId = :canonicalQuestionId or question.canonicalAlias = :canonicalQuestionId)
			  and question.clinicalReviewStatus = :reviewStatus
			  and version.status = :versionStatus
			""")
	List<Question> findPublishedByCanonicalQuestionId(
			@Param("canonicalQuestionId") String canonicalQuestionId,
			@Param("reviewStatus") ClinicalReviewStatus reviewStatus,
			@Param("versionStatus") QuestionnaireVersionStatus versionStatus);

	@Query("""
			select q from Question q
			join fetch q.questionnaireVersion v
			join fetch v.questionnaire qn
			where q.id = :id
			""")
	Optional<Question> findWithDetailsById(@Param("id") UUID id);

	@Query("""
			select q from Question q
			join fetch q.questionnaireVersion v
			join fetch v.questionnaire qn
			where q.canonicalQuestionId = :canonicalId or q.canonicalAlias = :canonicalId
			""")
	List<Question> findByCanonicalIdOrAlias(@Param("canonicalId") String canonicalId);
}
