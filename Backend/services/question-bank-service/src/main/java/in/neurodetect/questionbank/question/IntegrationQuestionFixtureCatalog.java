package in.neurodetect.questionbank.question;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import in.neurodetect.questionbank.exception.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
@Profile("integration & !production")
public class IntegrationQuestionFixtureCatalog {

	private static final int FIXTURE_VERSION = 1;
	private static final List<QuestionOptionResponse> SYNTHETIC_YES_NO = List.of(
			new QuestionOptionResponse("YES", "Yes (synthetic fixture)"),
			new QuestionOptionResponse("NO", "No (synthetic fixture)"));

	private final Map<String, Fixture> fixtures = createFixtures();

	public List<ServiceQuestionnaireResponse> manifest() {
		return fixtures.values().stream()
				.map(Fixture::questionnaireCode)
				.distinct()
				.sorted()
				.map(code -> new ServiceQuestionnaireResponse(code, FIXTURE_VERSION, "SYNTHETIC_TEST_ONLY"))
				.toList();
	}

	public QuestionContractResponse get(
			String questionnaireCode,
			int version,
			String questionId,
			String language) {
		if (!"en".equals(language)) {
			throw new ApiException(
					"TRANSLATION_UNAVAILABLE",
					"The synthetic integration fixture is available only in English.",
					HttpStatus.NOT_FOUND);
		}
		if (version != FIXTURE_VERSION) {
			throw new ApiException(
					"QUESTIONNAIRE_VERSION_NOT_FOUND",
					"The requested synthetic questionnaire version was not found.",
					HttpStatus.NOT_FOUND);
		}
		Fixture fixture = fixtures.get(questionId);
		if (fixture == null || !fixture.questionnaireCode().equals(questionnaireCode)) {
			throw new ApiException(
					"QUESTION_NOT_FOUND",
					"The requested synthetic question fixture was not found.",
					HttpStatus.NOT_FOUND);
		}
		return new QuestionContractResponse(
				fixture.questionnaireCode(),
				FIXTURE_VERSION,
				"en",
				fixture.questionId(),
				fixture.sourceQuestionNumber(),
				fixture.text(),
				"SINGLE_CHOICE",
				SYNTHETIC_YES_NO,
				"SYNTHETIC_TEST_ONLY",
				ClinicalReviewStatus.DRAFT);
	}

	private Map<String, Fixture> createFixtures() {
		Map<String, Fixture> result = new LinkedHashMap<>();
		add(result, "DEV-COMMON-001", "DEV_COMMON_FIXTURE", 1,
				"Synthetic development fixture only: confirm the general context item.");
		add(result, "DEV-COMMON-002", "DEV_COMMON_FIXTURE", 2,
				"Synthetic development fixture only: confirm the functional-context item.");
		add(result, "DEV-SAFETY-001", "DEV_COMMON_FIXTURE", 3,
				"Synthetic development fixture only: activate the test escalation path?");
		add(result, "DEV-ASD-001", "DEV_ASD_FIXTURE", 1,
				"Synthetic development fixture only: activate the social-communication branch?");
		add(result, "DEV-ADHD-001", "DEV_ADHD_FIXTURE", 1,
				"Synthetic development fixture only: activate the attention branch?");
		add(result, "DEV-AGE-001", "DEV_COMMON_FIXTURE", 4,
				"Synthetic development fixture only: answer the age-eligibility test item.");
		add(result, "DEV-ASD-002", "DEV_ASD_FIXTURE", 2,
				"Synthetic development fixture only: ASD-domain follow-up.");
		add(result, "DEV-ADHD-002", "DEV_ADHD_FIXTURE", 2,
				"Synthetic development fixture only: ADHD-domain follow-up.");
		add(result, "DEV-COMBINED-001", "DEV_COMBINED_FIXTURE", 1,
				"Synthetic development fixture only: combined-domain follow-up.");
		return Map.copyOf(result);
	}

	private void add(Map<String, Fixture> fixturesById, String id, String code, int number, String text) {
		fixturesById.put(id, new Fixture(id, code, number, text));
	}

	private record Fixture(
			String questionId,
			String questionnaireCode,
			int sourceQuestionNumber,
			String text) {
	}
}
