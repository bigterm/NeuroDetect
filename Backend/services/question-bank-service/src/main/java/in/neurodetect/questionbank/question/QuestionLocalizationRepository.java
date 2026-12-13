package in.neurodetect.questionbank.question;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionLocalizationRepository extends JpaRepository<QuestionLocalization, UUID> {

	Optional<QuestionLocalization> findByQuestion_IdAndLanguageCodeAndReviewStatus(
			UUID questionId,
			String languageCode,
			LocalizationReviewStatus reviewStatus);

	List<QuestionLocalization> findByQuestion_IdIn(Collection<UUID> questionIds);

	Optional<QuestionLocalization> findByQuestion_IdAndLanguageCode(UUID questionId, String languageCode);

	void deleteByQuestion_Id(UUID questionId);

	@Query("""
			select localization
			from QuestionLocalization localization
			where localization.question.id in :questionIds
			  and localization.languageCode = :languageCode
			  and localization.reviewStatus = :reviewStatus
			""")
	List<QuestionLocalization> findApprovedForQuestions(
			@Param("questionIds") Collection<UUID> questionIds,
			@Param("languageCode") String languageCode,
			@Param("reviewStatus") LocalizationReviewStatus reviewStatus);

	@Query("""
			select count(localization)
			from QuestionLocalization localization
			where localization.question.questionnaireVersion.id = :versionId
			  and localization.question.clinicalReviewStatus = :questionStatus
			  and localization.languageCode = :languageCode
			  and localization.reviewStatus = :localizationStatus
			""")
	long countApprovedForVersion(
			@Param("versionId") UUID versionId,
			@Param("languageCode") String languageCode,
			@Param("questionStatus") ClinicalReviewStatus questionStatus,
			@Param("localizationStatus") LocalizationReviewStatus localizationStatus);
}
