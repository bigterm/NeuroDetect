package in.neurodetect.identity.support;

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
	private JdbcTemplate cleanupJdbc;

	@BeforeEach
	void resetIsolatedTestDatabase() {
		String dbName = cleanupJdbc.queryForObject("select current_database()", String.class);
		if (dbName == null || !dbName.toLowerCase().contains("test")) {
			throw new IllegalStateException("Refusing to clean a database that is not explicitly a test database");
		}
		cleanupJdbc.execute("truncate table bff_sessions cascade");
		cleanupJdbc.execute("truncate table security_audit_events cascade");
		cleanupJdbc.execute("truncate table child_assessments cascade");
		cleanupJdbc.execute("truncate table case_access_grants cascade");
		cleanupJdbc.execute("truncate table consent_records cascade");
		cleanupJdbc.execute("truncate table caregiver_child_relationships cascade");
		cleanupJdbc.execute("truncate table child_profiles cascade");
		cleanupJdbc.execute("truncate table application_profiles cascade");

		cleanupJdbc.execute("""
				insert into consent_versions (id, code, version, title, content, text_sha256, effective_at, retired_at)
				values ('a1b2c3d4-e5f6-7890-abcd-ef1234567890', 'CAREGIVER_DATA_COLLECTION_DEV_V1', 1,
				        'Caregiver Developmental Questionnaire Consent (Development Draft)',
				        'PURPOSE OF DATA COLLECTION: NeuroDetect collects caregiver observations for screening.',
				        'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855', now(), null)
				on conflict (code, version) do nothing
				""");

		cleanupJdbc.execute("""
				insert into consent_versions (id, code, version, title, content, text_sha256, effective_at, retired_at)
				values ('b2c3d4e5-f6a7-8901-bcde-f12345678901', 'PRECLINICAL_RESEARCH_EVALUATION_V2', 2,
				        'NeuroDetect Pre-Clinical Research and Screening Evaluation Consent',
				        'REGULATORY AND CLINICAL DISCLAIMER: Pre-clinical algorithmic validation only.',
				        'd8e8fca2dc645169a9e32a67a030b49f2b84f3e6918d3618de42a22be220f17b', now(), null)
				on conflict (code, version) do nothing
				""");
	}

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> env("IDENTITY_TEST_DB_URL", "jdbc:postgresql://localhost:5432/identity_test_db"));
		registry.add("spring.datasource.username", () -> env("IDENTITY_TEST_DB_USER", System.getProperty("user.name")));
		registry.add("spring.datasource.password", () -> env("IDENTITY_TEST_DB_PASSWORD", ""));
	}

	private static String env(String name, String fallback) {
		String v = System.getenv(name);
		return v != null ? v : fallback;
	}
}
