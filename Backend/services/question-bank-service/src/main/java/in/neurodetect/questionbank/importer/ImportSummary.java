package in.neurodetect.questionbank.importer;

public record ImportSummary(
		int questionnairesProcessed,
		int insertedQuestions,
		int existingQuestions,
		int totalQuestions) {
}
