package in.neurodetect.review.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
public abstract class PostgreSqlIntegrationTest {

	@Autowired
	private JdbcTemplate cleanupJdbc;

	@BeforeEach
	void resetTables() {
		cleanupJdbc.execute("truncate table review_audit_events, review_decisions, review_notes, clinical_reviews cascade");
	}
}
