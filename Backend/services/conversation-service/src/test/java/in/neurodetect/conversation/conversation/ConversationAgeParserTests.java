package in.neurodetect.conversation.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConversationAgeParserTests {

	@Test
	void formatsAgeInYearsAndMonthsProperly() {
		assertThat(ConversationService.formatAgeYearsAndMonths(0)).isEqualTo("0 months");
		assertThat(ConversationService.formatAgeYearsAndMonths(1)).isEqualTo("1 month");
		assertThat(ConversationService.formatAgeYearsAndMonths(11)).isEqualTo("11 months");
		assertThat(ConversationService.formatAgeYearsAndMonths(12)).isEqualTo("1 year");
		assertThat(ConversationService.formatAgeYearsAndMonths(13)).isEqualTo("1 year, 1 month");
		assertThat(ConversationService.formatAgeYearsAndMonths(36)).isEqualTo("3 years");
		assertThat(ConversationService.formatAgeYearsAndMonths(50)).isEqualTo("4 years, 2 months")
				.isNotEqualTo("50");
		assertThat(ConversationService.formatAgeYearsAndMonths(48)).isEqualTo("4 years");
		assertThat(ConversationService.formatAgeYearsAndMonths(52)).isEqualTo("4 years, 4 months");
	}

	@Test
	void parsesAgeMonthsFromIntegerDirectly() {
		assertThat(ConversationService.parseAgeMonths(48, null)).isEqualTo(48);
		assertThat(ConversationService.parseAgeMonths(50, "ignored text")).isEqualTo(50);
	}

	@Test
	void parsesAgeMonthsFromNaturalLanguageText() {
		// "4 years 2 months"
		assertThat(ConversationService.parseAgeMonths(null, "4 years 2 months")).isEqualTo(50);
		assertThat(ConversationService.parseAgeMonths(null, "4 yrs 2 mos")).isEqualTo(50);
		assertThat(ConversationService.parseAgeMonths(null, "4 years and 2 months")).isEqualTo(50);
		assertThat(ConversationService.parseAgeMonths(null, "4y 2m")).isEqualTo(50);

		// "3 years"
		assertThat(ConversationService.parseAgeMonths(null, "3 years")).isEqualTo(36);
		assertThat(ConversationService.parseAgeMonths(null, "3 yrs")).isEqualTo(36);
		assertThat(ConversationService.parseAgeMonths(null, "3.5 years")).isEqualTo(42);

		// "18 months"
		assertThat(ConversationService.parseAgeMonths(null, "18 months")).isEqualTo(18);
		assertThat(ConversationService.parseAgeMonths(null, "18 mos")).isEqualTo(18);

		// Raw number as string
		assertThat(ConversationService.parseAgeMonths(null, "48")).isEqualTo(48);

		// Invalid string
		assertThat(ConversationService.parseAgeMonths(null, "not an age")).isNull();
		assertThat(ConversationService.parseAgeMonths(null, "")).isNull();
		assertThat(ConversationService.parseAgeMonths(null, null)).isNull();
	}
}
