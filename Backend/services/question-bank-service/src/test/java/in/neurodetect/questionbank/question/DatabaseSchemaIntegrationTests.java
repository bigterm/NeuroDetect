package in.neurodetect.questionbank.question;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DatabaseSchemaIntegrationTests extends PostgreSqlIntegrationTest {

	private final JdbcTemplate jdbcTemplate;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;

	@Autowired
	DatabaseSchemaIntegrationTests(
			JdbcTemplate jdbcTemplate,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository) {
		this.jdbcTemplate = jdbcTemplate;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
	}

	@Test
	void flywayCreatedExpectedTablesAndAppliedMigration() {
		List<String> tables = jdbcTemplate.queryForList("""
				select table_name
				from information_schema.tables
				where table_schema = 'public'
				  and table_name in (
				      'questionnaires',
				      'questionnaire_versions',
				      'questions',
				      'question_localizations')
				order by table_name
				""", String.class);

		assertThat(tables).containsExactly(
				"question_localizations",
				"questionnaire_versions",
				"questionnaires",
				"questions");
		Boolean migrationSucceeded = jdbcTemplate.queryForObject(
				"select success from flyway_schema_history where version = '1'",
				Boolean.class);
		assertThat(migrationSucceeded).isTrue();
	}

	@Test
	void duplicateQuestionnaireVersionIsRejected() {
		Questionnaire questionnaire = saveQuestionnaire("SCHEMA_VERSION_TEST");
		versionRepository.saveAndFlush(QuestionnaireVersion.createDraft(questionnaire, 1, null));

		assertThatThrownBy(() -> versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(questionnaire, 1, null)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void duplicateSourceNumberIsRejected() {
		Questionnaire questionnaire = saveQuestionnaire("SCHEMA_SOURCE_TEST");
		QuestionnaireVersion version = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(questionnaire, 1, null));
		questionRepository.saveAndFlush(question(version, "SCHEMA-P-001", 1, 1));

		assertThatThrownBy(() -> questionRepository.saveAndFlush(
				question(version, "SCHEMA-P-002", 1, 2)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void questionnaireVersionForeignKeyIsEnforced() {
		assertThatThrownBy(() -> jdbcTemplate.update("""
				insert into questionnaire_versions (
				    id, questionnaire_id, version_number, status, created_at)
				values (?, ?, 1, 'DRAFT', current_timestamp)
				""", UUID.randomUUID(), UUID.randomUUID()))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void questionsAreRetrievedInStableDisplayOrder() {
		Questionnaire questionnaire = saveQuestionnaire("SCHEMA_ORDER_TEST");
		QuestionnaireVersion version = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(questionnaire, 1, null));
		questionRepository.save(question(version, "ORDER-P-002", 2, 2));
		questionRepository.save(question(version, "ORDER-P-001", 1, 1));
		questionRepository.flush();

		List<String> ids = questionRepository.findByQuestionnaireVersion_Id(
				version.getId(),
				PageRequest.of(0, 20, Sort.by("displayOrder")))
				.map(Question::getCanonicalQuestionId)
				.getContent();
		assertThat(ids).containsExactly("ORDER-P-001", "ORDER-P-002");
	}

	@Test
	void publicationRejectsClinicallyUnapprovedQuestions() {
		Questionnaire questionnaire = saveQuestionnaire("SCHEMA_REVIEW_TEST");
		QuestionnaireVersion version = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(questionnaire, 1, null));
		questionRepository.saveAndFlush(question(version, "REVIEW-P-001", 1, 1));
		version.moveToReview();
		version.publish(Instant.now());

		assertThatThrownBy(() -> versionRepository.saveAndFlush(version))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("could not execute statement");
	}

	@Test
	void archivedQuestionContentRemainsImmutable() {
		Questionnaire questionnaire = saveQuestionnaire("SCHEMA_ARCHIVE_TEST");
		QuestionnaireVersion version = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(questionnaire, 1, null));
		Question approved = Question.create(
				version,
				"ARCHIVE-P-001",
				1,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Synthetic approved schema test question",
				"en",
				1,
				null,
				null,
				ClinicalReviewStatus.APPROVED);
		questionRepository.saveAndFlush(approved);
		version.moveToReview();
		version.publish(Instant.now());
		versionRepository.saveAndFlush(version);
		jdbcTemplate.update("update questionnaire_versions set status = 'ARCHIVED' where id = ?", version.getId());

		assertThatThrownBy(() -> jdbcTemplate.update(
				"update questions set original_text = 'Changed' where id = ?",
				approved.getId()))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("immutable");
	}

	@Test
	void canonicalQuestionIdCannotBeReusedAcrossQuestionnaires() {
		Questionnaire first = saveQuestionnaire("SCHEMA_CANONICAL_ONE");
		QuestionnaireVersion firstVersion = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(first, 1, null));
		questionRepository.saveAndFlush(question(firstVersion, "SHARED-P-001", 1, 1));

		Questionnaire second = saveQuestionnaire("SCHEMA_CANONICAL_TWO");
		QuestionnaireVersion secondVersion = versionRepository.saveAndFlush(
				QuestionnaireVersion.createDraft(second, 1, null));

		assertThatThrownBy(() -> questionRepository.saveAndFlush(
				question(secondVersion, "SHARED-P-001", 1, 1)))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("could not execute statement");
	}

	private Questionnaire saveQuestionnaire(String code) {
		return questionnaireRepository.saveAndFlush(Questionnaire.create(
				code,
				"Synthetic schema test questionnaire",
				QuestionnaireCategory.ASD,
				RespondentType.CAREGIVER));
	}

	private Question question(QuestionnaireVersion version, String canonicalId, int sourceNumber, int order) {
		return Question.create(
				version,
				canonicalId,
				sourceNumber,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Synthetic schema test question " + sourceNumber,
				"en",
				order,
				null,
				null,
				ClinicalReviewStatus.DRAFT);
	}
}
