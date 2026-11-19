package in.neurodetect.questionbank.importer;

import in.neurodetect.questionbank.questionnaire.QuestionnaireCategory;

enum QuestionnaireImportDefinition {
	ASD(
			"CASST_ASD_PARENT",
			"CASST ASD Parent",
			QuestionnaireCategory.ASD,
			"ASD-P",
			155,
			"casst-asd-parent.csv"),
	ADHD(
			"CASST_ADHD_PARENT",
			"CASST ADHD Parent",
			QuestionnaireCategory.ADHD,
			"ADHD-P",
			108,
			"casst-adhd-parent.csv"),
	COMBINED(
			"CASST_COMBINED_PARENT",
			"CASST Combined Parent",
			QuestionnaireCategory.COMBINED,
			"COMBINED-P",
			60,
			"casst-combined-parent.csv");

	private final String code;
	private final String name;
	private final QuestionnaireCategory category;
	private final String canonicalPrefix;
	private final int expectedCount;
	private final String fileName;

	QuestionnaireImportDefinition(
			String code,
			String name,
			QuestionnaireCategory category,
			String canonicalPrefix,
			int expectedCount,
			String fileName) {
		this.code = code;
		this.name = name;
		this.category = category;
		this.canonicalPrefix = canonicalPrefix;
		this.expectedCount = expectedCount;
		this.fileName = fileName;
	}

	String code() {
		return code;
	}

	String displayName() {
		return name;
	}

	QuestionnaireCategory category() {
		return category;
	}

	String canonicalId(int sourceNumber) {
		return "%s-%03d".formatted(canonicalPrefix, sourceNumber);
	}

	int expectedCount() {
		return expectedCount;
	}

	String fileName() {
		return fileName;
	}
}
