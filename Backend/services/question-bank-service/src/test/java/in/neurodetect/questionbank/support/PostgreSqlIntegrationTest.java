package in.neurodetect.questionbank.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public abstract class PostgreSqlIntegrationTest {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> environmentOrDefault(
				"QUESTION_BANK_TEST_DB_URL",
				"jdbc:postgresql://localhost:5432/questionnaire_test_db"));
		registry.add("spring.datasource.username", () -> environmentOrDefault(
				"QUESTION_BANK_TEST_DB_USER",
				System.getProperty("user.name")));
		registry.add("spring.datasource.password", () -> environmentOrDefault(
				"QUESTION_BANK_TEST_DB_PASSWORD",
				""));
		registry.add("question-bank.service-key", () -> "test-service-key");
		registry.add("neurodetect.security.enabled", () -> "false");
	}

	private static String environmentOrDefault(String name, String fallback) {
		String value = System.getenv(name);
		return value == null ? fallback : value;
	}
}
