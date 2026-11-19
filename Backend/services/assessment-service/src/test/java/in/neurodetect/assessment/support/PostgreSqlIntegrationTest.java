package in.neurodetect.assessment.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgreSqlIntegrationTest {

	@DynamicPropertySource
	static void databaseProperties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> environmentOrDefault(
				"ASSESSMENT_TEST_DB_URL",
				"jdbc:postgresql://localhost:5432/assessment_test_db"));
		registry.add("spring.datasource.username", () -> environmentOrDefault(
				"ASSESSMENT_TEST_DB_USER",
				System.getProperty("user.name")));
		registry.add("spring.datasource.password", () -> environmentOrDefault(
				"ASSESSMENT_TEST_DB_PASSWORD",
				""));
	}

	private static String environmentOrDefault(String name, String fallback) {
		String value = System.getenv(name);
		return value == null ? fallback : value;
	}
}
