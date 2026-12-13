package in.neurodetect.questionbank.questionnaire;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionnaireVersionRepository extends JpaRepository<QuestionnaireVersion, UUID> {

	Optional<QuestionnaireVersion> findByQuestionnaireAndVersionNumber(
			Questionnaire questionnaire,
			int versionNumber);

	Optional<QuestionnaireVersion> findByQuestionnaireAndStatus(
			Questionnaire questionnaire,
			QuestionnaireVersionStatus status);

	List<QuestionnaireVersion> findByQuestionnaireOrderByVersionNumberDesc(
			Questionnaire questionnaire);

	@Query("""
			select version
			from QuestionnaireVersion version
			join fetch version.questionnaire questionnaire
			where version.status = :status
			order by questionnaire.code
			""")
	List<QuestionnaireVersion> findAllWithQuestionnaireByStatus(
			@Param("status") QuestionnaireVersionStatus status);
}
