package in.neurodetect.conversation.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgreSqlIntegrationTest {

	@Autowired
	private JdbcTemplate cleanupJdbcTemplate;

	@BeforeEach
	void resetIsolatedTestDatabase() {
		String databaseName = cleanupJdbcTemplate.queryForObject("select current_database()", String.class);
		if (databaseName == null || !databaseName.toLowerCase().contains("test")) {
			throw new IllegalStateException("Refusing to clean a database that is not explicitly a test database");
		}
		cleanupJdbcTemplate.execute("truncate table conversations cascade");
	}

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> environmentOrDefault(
				"CONVERSATION_TEST_DB_URL",
				"jdbc:postgresql://localhost:5432/conversation_audit_test_db"));
		registry.add("spring.datasource.username", () -> environmentOrDefault(
				"CONVERSATION_TEST_DB_USER",
				System.getProperty("user.name")));
		registry.add("spring.datasource.password", () -> environmentOrDefault(
				"CONVERSATION_TEST_DB_PASSWORD",
				""));
		registry.add("assessment-service.base-url", () -> "http://127.0.0.1:1");
		registry.add("neurodetect.security.enabled", () -> "false");
	}

	private static String environmentOrDefault(String name, String fallback) {
		String value = System.getenv(name);
		return value == null ? fallback : value;
	}
}
