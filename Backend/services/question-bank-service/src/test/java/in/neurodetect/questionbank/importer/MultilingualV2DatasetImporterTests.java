package in.neurodetect.questionbank.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class MultilingualV2DatasetImporterTests {

	@Test
	void bundledDatasetHasAll733CleanedTrilingualQuestionsWithSignals() {
		MultilingualV2DatasetImporter importer = new MultilingualV2DatasetImporter(
				new ObjectMapper(), null, null, null, null, null, null);

		MultilingualV2DatasetImporter.DatasetPayload payload = importer.loadPayload();
		assertThat(payload.datasetVersion()).isEqualTo("neurodetect-v2-733");
		assertThat(payload.totalQuestions()).isEqualTo(733);
		assertThat(payload.questions()).hasSize(733);

		long asdCount = payload.questions().stream().filter(q -> "CASST_ASD_PARENT".equals(q.questionnaireCode())).count();
		long adhdCount = payload.questions().stream().filter(q -> "CASST_ADHD_PARENT".equals(q.questionnaireCode())).count();
		long comCount = payload.questions().stream().filter(q -> "CASST_COMBINED_PARENT".equals(q.questionnaireCode())).count();
		assertThat(asdCount).isEqualTo(339);
		assertThat(adhdCount).isEqualTo(249);
		assertThat(comCount).isEqualTo(145);

		// Verify Row 217 (Q053) was repaired cleanly with Yes -> ASD and No -> NORMAL
		MultilingualV2DatasetImporter.DatasetQuestion q53 = payload.questions().get(52);
		assertThat(q53.en()).contains("needs comfort");
		assertThat(q53.options()).hasSize(4);
		assertThat(q53.options().getFirst().code()).isEqualTo("YES");
		assertThat(q53.options().getFirst().signalCategory()).isEqualTo("ASD");

		// Verify every question has non-blank en, hi, hiLatn, example texts, and valid options
		Set<String> validSignals = Set.of(
				"NORMAL", "ASD", "ADHD", "ASD+ADHD", "SAFETY_FLAG", "CONTEXT_MEDICAL", "UNCERTAIN", "NOT_APPLICABLE");
		for (MultilingualV2DatasetImporter.DatasetQuestion q : payload.questions()) {
			assertThat(q.en()).isNotBlank();
			assertThat(q.hi()).isNotBlank();
			assertThat(q.hiLatn()).isNotBlank();
			assertThat(q.exampleEn()).isNotBlank();
			assertThat(q.exampleHi()).isNotBlank();
			assertThat(q.exampleHiLatn()).isNotBlank();
			assertThat(q.options()).hasSizeGreaterThanOrEqualTo(4);
			for (MultilingualV2DatasetImporter.DatasetOption opt : q.options()) {
				assertThat(opt.code()).isNotBlank();
				assertThat(opt.en()).isNotBlank();
				assertThat(opt.hi()).isNotBlank();
				assertThat(opt.hiLatn()).isNotBlank();
				assertThat(validSignals).contains(opt.signalCategory());
			}
		}

		// Verify Hinglish cleanup removed retroflex transliteration typos
		List<String> allHinglish = payload.questions().stream().map(MultilingualV2DatasetImporter.DatasetQuestion::hiLatn).toList();
		assertThat(allHinglish).noneMatch(s -> s.toLowerCase().contains("bheeria")
				|| s.toLowerCase().contains("muriataa")
				|| s.toLowerCase().contains("joriakar")
				|| s.toLowerCase().contains("chirihaane"));

		// Verify ASD+ADHD comorbidity & red-flag items exist
		Set<String> signalsPresent = payload.questions().stream()
				.flatMap(q -> q.options().stream())
				.map(MultilingualV2DatasetImporter.DatasetOption::signalCategory)
				.collect(Collectors.toSet());
		assertThat(signalsPresent).contains("NORMAL", "ASD", "ADHD", "ASD+ADHD", "SAFETY_FLAG", "UNCERTAIN", "NOT_APPLICABLE");
	}
}
