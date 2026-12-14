package in.neurodetect.aimodel.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AiModelEnginesTests {

	private final PiiScrubber scrubber = new PiiScrubber();
	private final DatasetManifestValidator validator = new DatasetManifestValidator(new ObjectMapper(), scrubber);
	private final DeterministicSafetyEvaluator evaluator = new DeterministicSafetyEvaluator();

	@Test
	void piiScrubberRedactsEmailsPhonesAadhaarAndNames() {
		String raw = "Child name: Aarav Sharma, contact 9876543210, email parent@example.com, id 1234 5678 9012.";
		String scrubbed = scrubber.scrub(raw);
		assertThat(scrubbed).doesNotContain("Aarav Sharma", "9876543210", "parent@example.com", "1234 5678 9012");
		assertThat(scrubbed).contains("[REDACTED_PHONE]", "[REDACTED_EMAIL]", "[REDACTED_ID]");
	}

	@Test
	void validatorParsesSftAndDpoJsonlAndRedactsPii() {
		String jsonl = """
				{"prompt":"Age 60m, contact 9876543210, distractibility high","chosen":"ADHD","rejected":"ASD"}
				{"prompt":"Age 48m, social reciprocity reduced","chosen":"ASD","rejected":"HEALTHY"}
				not-valid-json
				""";
		var report = validator.validateAndScrubJsonl(jsonl);
		assertThat(report.detectedFormat()).isEqualTo("DPO_JSONL");
		assertThat(report.totalLines()).isEqualTo(3);
		assertThat(report.validLines()).isEqualTo(2);
		assertThat(report.invalidLines()).isEqualTo(1);
		assertThat(report.piiRedactedLines()).isEqualTo(1);
		assertThat(report.scrubbedJsonl()).doesNotContain("9876543210");
	}

	@Test
	void safetyEvaluatorBlocksUnscrubbedOrUnconsentedDatasetsAndPassesValidCandidates() {
		var blocked = evaluator.evaluateCandidate(0.81, 0.76, 0.84, 50, 10, false, true);
		assertThat(blocked.safetyGatePassed()).isFalse();

		var passed = evaluator.evaluateCandidate(0.81, 0.76, 0.84, 50, 10, true, true);
		assertThat(passed.safetyGatePassed()).isTrue();
		assertThat(passed.overallAccuracy()).isGreaterThan(0.81);
		assertThat(passed.asdAdhdF1()).isGreaterThan(0.76);
	}
}
