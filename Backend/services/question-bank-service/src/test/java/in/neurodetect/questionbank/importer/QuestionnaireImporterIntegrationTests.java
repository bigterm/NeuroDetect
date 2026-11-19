package in.neurodetect.questionbank.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import in.neurodetect.questionbank.question.ClinicalReviewStatus;
import in.neurodetect.questionbank.question.Question;
import in.neurodetect.questionbank.question.QuestionRepository;
import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import in.neurodetect.questionbank.support.PostgreSqlIntegrationTest;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;

class QuestionnaireImporterIntegrationTests extends PostgreSqlIntegrationTest {

	private final QuestionnaireImporter importer;
	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;

	@Autowired
	QuestionnaireImporterIntegrationTests(
			QuestionnaireImporter importer,
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository) {
		this.importer = importer;
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
	}

	@Test
	void importsAllExpectedSyntheticCountsAsDraftAndIsIdempotent(@TempDir Path sourceDirectory) throws IOException {
		writeValidSyntheticFiles(sourceDirectory);

		ImportSummary firstImport = importer.importFrom(sourceDirectory);
		assertThat(firstImport.questionnairesProcessed()).isEqualTo(3);
		assertThat(firstImport.insertedQuestions()).isEqualTo(323);
		assertThat(firstImport.existingQuestions()).isZero();
		assertThat(firstImport.totalQuestions()).isEqualTo(323);
		assertThat(questionnaireRepository.count()).isEqualTo(3);
		assertThat(versionRepository.count()).isEqualTo(3);
		assertThat(questionRepository.count()).isEqualTo(323);

		List<Question> questions = questionRepository.findAll();
		assertThat(questions)
				.extracting(Question::getCanonicalQuestionId)
				.contains("ASD-P-001", "ASD-P-155", "ADHD-P-001", "ADHD-P-108", "COMBINED-P-001", "COMBINED-P-060")
				.doesNotHaveDuplicates();
		assertThat(questions)
				.extracting(Question::getClinicalReviewStatus)
				.containsOnly(ClinicalReviewStatus.DRAFT);
		assertThat(versionRepository.findAll())
				.extracting(QuestionnaireVersion::getStatus)
				.containsOnly(QuestionnaireVersionStatus.DRAFT);

		ImportSummary secondImport = importer.importFrom(sourceDirectory);
		assertThat(secondImport.insertedQuestions()).isZero();
		assertThat(secondImport.existingQuestions()).isEqualTo(323);
		assertThat(secondImport.totalQuestions()).isEqualTo(323);
		assertThat(questionRepository.count()).isEqualTo(323);
	}

	@Test
	void importsEveryReviewedSourceRowWithoutChangingIdentityOrText() throws IOException {
		Path reviewedSourceDirectory = new ClassPathResource("question-import").getFile().toPath();

		ImportSummary summary = importer.importFrom(reviewedSourceDirectory);

		assertThat(summary.insertedQuestions()).isEqualTo(323);
		for (QuestionnaireImportDefinition definition : QuestionnaireImportDefinition.values()) {
			Questionnaire questionnaire = questionnaireRepository.findByCode(definition.code()).orElseThrow();
			QuestionnaireVersion version = versionRepository
					.findByQuestionnaireAndVersionNumber(questionnaire, 1)
					.orElseThrow();
			List<Question> persisted = questionRepository
					.findByQuestionnaireVersion_IdOrderByDisplayOrder(version.getId());
			List<CSVRecord> sourceRows;
			try (Reader reader = Files.newBufferedReader(
					reviewedSourceDirectory.resolve(definition.fileName()),
					StandardCharsets.UTF_8);
					CSVParser parser = CSVFormat.DEFAULT.builder()
							.setHeader()
							.setSkipHeaderRecord(true)
							.get()
							.parse(reader)) {
				sourceRows = parser.getRecords();
			}
			assertThat(persisted).hasSize(definition.expectedCount());
			for (int index = 0; index < sourceRows.size(); index++) {
				CSVRecord source = sourceRows.get(index);
				Question stored = persisted.get(index);
				int sourceNumber = Integer.parseInt(source.get("source_question_number"));
				assertThat(stored.getCanonicalQuestionId()).isEqualTo(definition.canonicalId(sourceNumber));
				assertThat(stored.getSourceQuestionNumber()).isEqualTo(sourceNumber);
				assertThat(stored.getSourceDocument()).isEqualTo(source.get("source_document"));
				assertThat(stored.getOriginalText()).isEqualTo(source.get("original_text"));
				assertThat(stored.getClinicalReviewStatus()).isEqualTo(ClinicalReviewStatus.DRAFT);
			}
		}
	}

	@Test
	void rejectsMissingQuestionNumbersBeforeWritingAnything(@TempDir Path sourceDirectory) throws IOException {
		writeValidSyntheticFiles(sourceDirectory);
		writeSyntheticFile(
				sourceDirectory,
				QuestionnaireImportDefinition.COMBINED,
				QuestionnaireImportDefinition.COMBINED.expectedCount() - 1,
				false,
				false);

		assertThatThrownBy(() -> importer.importFrom(sourceDirectory))
				.isInstanceOf(QuestionImportException.class)
				.hasMessageContaining("Expected 60 questions");
		assertThat(questionRepository.count()).isZero();
		assertThat(questionnaireRepository.count()).isZero();
	}

	@Test
	void rejectsDuplicateSourceNumbers(@TempDir Path sourceDirectory) throws IOException {
		writeValidSyntheticFiles(sourceDirectory);
		writeSyntheticFile(sourceDirectory, QuestionnaireImportDefinition.COMBINED, 60, true, false);

		assertThatThrownBy(() -> importer.importFrom(sourceDirectory))
				.isInstanceOf(QuestionImportException.class)
				.hasMessageContaining("Duplicate source question number");
		assertThat(questionRepository.count()).isZero();
	}

	@Test
	void rejectsBlankQuestionText(@TempDir Path sourceDirectory) throws IOException {
		writeValidSyntheticFiles(sourceDirectory);
		writeSyntheticFile(sourceDirectory, QuestionnaireImportDefinition.COMBINED, 60, false, true);

		assertThatThrownBy(() -> importer.importFrom(sourceDirectory))
				.isInstanceOf(QuestionImportException.class)
				.hasMessageContaining("Missing question text");
		assertThat(questionRepository.count()).isZero();
	}

	@Test
	void neverOverwritesAPublishedVersion(@TempDir Path sourceDirectory) throws IOException {
		writeValidSyntheticFiles(sourceDirectory);
		Questionnaire questionnaire = questionnaireRepository.save(Questionnaire.create(
				QuestionnaireImportDefinition.ASD.code(),
				QuestionnaireImportDefinition.ASD.displayName(),
				QuestionnaireImportDefinition.ASD.category(),
				RespondentType.CAREGIVER));
		QuestionnaireVersion version = versionRepository.save(
				QuestionnaireVersion.createDraft(questionnaire, 1, "Synthetic test-only content"));
		questionRepository.saveAndFlush(Question.create(
				version,
				"ASD-P-001",
				1,
				"SYNTHETIC_TEST_ONLY.pdf",
				"Synthetic approved question",
				"en",
				1,
				null,
				null,
				ClinicalReviewStatus.APPROVED));
		version.moveToReview();
		version.publish(Instant.now());
		versionRepository.saveAndFlush(version);

		assertThatThrownBy(() -> importer.importFrom(sourceDirectory))
				.isInstanceOf(QuestionImportException.class)
				.hasMessageContaining("is not a draft");
		assertThat(questionRepository.count()).isEqualTo(1);
	}

	private void writeValidSyntheticFiles(Path sourceDirectory) throws IOException {
		for (QuestionnaireImportDefinition definition : QuestionnaireImportDefinition.values()) {
			writeSyntheticFile(sourceDirectory, definition, definition.expectedCount(), false, false);
		}
	}

	private void writeSyntheticFile(
			Path sourceDirectory,
			QuestionnaireImportDefinition definition,
			int count,
			boolean duplicateLastNumber,
			boolean blankLastText) throws IOException {
		Path output = sourceDirectory.resolve(definition.fileName());
		try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8);
				CSVPrinter printer = CSVFormat.DEFAULT.builder()
						.setHeader("source_question_number", "source_document", "original_text")
						.get()
						.print(writer)) {
			for (int number = 1; number <= count; number++) {
				int sourceNumber = duplicateLastNumber && number == count ? count - 1 : number;
				String text = blankLastText && number == count
						? "   "
						: "Synthetic test-only question " + number + " for " + definition.code();
				printer.printRecord(sourceNumber, "SYNTHETIC_TEST_ONLY.pdf", text);
			}
		}
	}
}
