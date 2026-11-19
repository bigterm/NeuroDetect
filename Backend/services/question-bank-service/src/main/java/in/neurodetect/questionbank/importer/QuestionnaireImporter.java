package in.neurodetect.questionbank.importer;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import in.neurodetect.questionbank.question.ClinicalReviewStatus;
import in.neurodetect.questionbank.question.Question;
import in.neurodetect.questionbank.question.QuestionRepository;
import in.neurodetect.questionbank.questionnaire.Questionnaire;
import in.neurodetect.questionbank.questionnaire.QuestionnaireRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersion;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionRepository;
import in.neurodetect.questionbank.questionnaire.QuestionnaireVersionStatus;
import in.neurodetect.questionbank.questionnaire.RespondentType;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QuestionnaireImporter {

	private static final int INITIAL_VERSION = 1;
	private static final Set<String> REQUIRED_HEADERS = Set.of(
			"source_question_number",
			"source_document",
			"original_text");

	private final QuestionnaireRepository questionnaireRepository;
	private final QuestionnaireVersionRepository versionRepository;
	private final QuestionRepository questionRepository;

	public QuestionnaireImporter(
			QuestionnaireRepository questionnaireRepository,
			QuestionnaireVersionRepository versionRepository,
			QuestionRepository questionRepository) {
		this.questionnaireRepository = questionnaireRepository;
		this.versionRepository = versionRepository;
		this.questionRepository = questionRepository;
	}

	@Transactional
	public ImportSummary importFrom(Path sourceDirectory) {
		if (sourceDirectory == null || !Files.isDirectory(sourceDirectory)) {
			throw new QuestionImportException("The configured question import directory does not exist");
		}

		Map<QuestionnaireImportDefinition, List<SourceQuestion>> parsed = new EnumMap<>(
				QuestionnaireImportDefinition.class);
		for (QuestionnaireImportDefinition definition : QuestionnaireImportDefinition.values()) {
			parsed.put(definition, readAndValidate(sourceDirectory.resolve(definition.fileName()), definition));
		}

		int insertedQuestions = 0;
		int existingQuestions = 0;
		for (QuestionnaireImportDefinition definition : QuestionnaireImportDefinition.values()) {
			ImportCounts counts = importQuestionnaire(definition, parsed.get(definition));
			insertedQuestions += counts.inserted();
			existingQuestions += counts.existing();
		}
		return new ImportSummary(
				QuestionnaireImportDefinition.values().length,
				insertedQuestions,
				existingQuestions,
				insertedQuestions + existingQuestions);
	}

	private ImportCounts importQuestionnaire(
			QuestionnaireImportDefinition definition,
			List<SourceQuestion> sourceQuestions) {
		Questionnaire questionnaire = questionnaireRepository.findByCode(definition.code())
				.orElseGet(() -> questionnaireRepository.save(Questionnaire.create(
						definition.code(),
						definition.displayName(),
						definition.category(),
						RespondentType.CAREGIVER)));
		validateQuestionnaireIdentity(questionnaire, definition);

		QuestionnaireVersion version = versionRepository
				.findByQuestionnaireAndVersionNumber(questionnaire, INITIAL_VERSION)
				.orElseGet(() -> versionRepository.save(QuestionnaireVersion.createDraft(
						questionnaire,
						INITIAL_VERSION,
						"Source import; clinical review pending.")));
		if (version.getStatus() != QuestionnaireVersionStatus.DRAFT) {
			throw new QuestionImportException(
					"Questionnaire " + definition.code() + " version 1 is not a draft and cannot be imported");
		}

		List<Question> existing = questionRepository.findByQuestionnaireVersion_IdOrderByDisplayOrder(version.getId());
		if (!existing.isEmpty()) {
			verifyIdempotentMatch(definition, existing, sourceQuestions);
			return new ImportCounts(0, existing.size());
		}

		List<Question> questions = new ArrayList<>(sourceQuestions.size());
		for (SourceQuestion source : sourceQuestions) {
			questions.add(Question.create(
					version,
					definition.canonicalId(source.sourceQuestionNumber()),
					source.sourceQuestionNumber(),
					source.sourceDocument(),
					source.originalText(),
					"en",
					source.sourceQuestionNumber(),
					null,
					null,
					ClinicalReviewStatus.DRAFT));
		}
		questionRepository.saveAll(questions);
		questionRepository.flush();
		return new ImportCounts(questions.size(), 0);
	}

	private List<SourceQuestion> readAndValidate(Path sourceFile, QuestionnaireImportDefinition definition) {
		if (!Files.isRegularFile(sourceFile)) {
			throw new QuestionImportException("Required import file is missing: " + sourceFile.getFileName());
		}

		List<SourceQuestion> questions = new ArrayList<>();
		Set<Integer> numbers = new HashSet<>();
		try (Reader reader = Files.newBufferedReader(sourceFile, StandardCharsets.UTF_8);
				CSVParser parser = CSVFormat.DEFAULT.builder()
						.setHeader()
						.setSkipHeaderRecord(true)
						.setIgnoreEmptyLines(true)
						.get()
						.parse(reader)) {
			if (!parser.getHeaderMap().keySet().equals(REQUIRED_HEADERS)) {
				throw new QuestionImportException(
						"Import file " + sourceFile.getFileName() + " must contain exactly these headers: "
								+ REQUIRED_HEADERS);
			}

			for (CSVRecord record : parser) {
				int sourceNumber = parseSourceNumber(record, sourceFile);
				String sourceDocument = record.get("source_document");
				String originalText = record.get("original_text");
				if (!numbers.add(sourceNumber)) {
					throw new QuestionImportException(
							"Duplicate source question number " + sourceNumber + " in " + sourceFile.getFileName());
				}
				if (sourceDocument == null || sourceDocument.isBlank()) {
					throw new QuestionImportException(
							"Missing source document at CSV record " + record.getRecordNumber());
				}
				if (originalText == null || originalText.isBlank()) {
					throw new QuestionImportException(
							"Missing question text at CSV record " + record.getRecordNumber());
				}
				questions.add(new SourceQuestion(sourceNumber, sourceDocument, originalText));
			}
		}
		catch (IOException | IllegalArgumentException exception) {
			throw new QuestionImportException("Could not read import file " + sourceFile.getFileName(), exception);
		}

		if (questions.size() != definition.expectedCount()) {
			throw new QuestionImportException(
					"Expected " + definition.expectedCount() + " questions in " + sourceFile.getFileName()
							+ " but found " + questions.size());
		}
		for (int expectedNumber = 1; expectedNumber <= definition.expectedCount(); expectedNumber++) {
			if (!numbers.contains(expectedNumber)) {
				throw new QuestionImportException(
						"Missing source question number " + expectedNumber + " in " + sourceFile.getFileName());
			}
		}
		questions.sort((left, right) -> Integer.compare(left.sourceQuestionNumber(), right.sourceQuestionNumber()));
		return List.copyOf(questions);
	}

	private int parseSourceNumber(CSVRecord record, Path sourceFile) {
		try {
			int value = Integer.parseInt(record.get("source_question_number").trim());
			if (value < 1) {
				throw new NumberFormatException("not positive");
			}
			return value;
		}
		catch (NumberFormatException exception) {
			throw new QuestionImportException(
					"Invalid source question number at CSV record " + record.getRecordNumber()
							+ " in " + sourceFile.getFileName(),
					exception);
		}
	}

	private void validateQuestionnaireIdentity(
			Questionnaire questionnaire,
			QuestionnaireImportDefinition definition) {
		if (questionnaire.getCategory() != definition.category()
				|| questionnaire.getRespondentType() != RespondentType.CAREGIVER) {
			throw new QuestionImportException(
					"Existing questionnaire metadata conflicts with import definition for " + definition.code());
		}
	}

	private void verifyIdempotentMatch(
			QuestionnaireImportDefinition definition,
			List<Question> existing,
			List<SourceQuestion> sourceQuestions) {
		if (existing.size() != sourceQuestions.size()) {
			throw new QuestionImportException(
					"Existing draft is incomplete for " + definition.code() + "; refusing to overwrite it");
		}
		for (int index = 0; index < existing.size(); index++) {
			Question persisted = existing.get(index);
			SourceQuestion source = sourceQuestions.get(index);
			boolean matches = persisted.getSourceQuestionNumber() == source.sourceQuestionNumber()
					&& persisted.getDisplayOrder() == source.sourceQuestionNumber()
					&& persisted.getCanonicalQuestionId().equals(definition.canonicalId(source.sourceQuestionNumber()))
					&& persisted.getSourceDocument().equals(source.sourceDocument())
					&& persisted.getOriginalText().equals(source.originalText())
					&& persisted.getSourceLanguage().equals("en")
					&& persisted.getClinicalReviewStatus() == ClinicalReviewStatus.DRAFT;
			if (!matches) {
				throw new QuestionImportException(
						"Existing draft content differs for " + persisted.getCanonicalQuestionId()
								+ "; refusing to overwrite it");
			}
		}
	}

	private record ImportCounts(int inserted, int existing) {
	}
}
