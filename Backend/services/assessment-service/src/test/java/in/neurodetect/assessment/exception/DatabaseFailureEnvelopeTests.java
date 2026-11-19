package in.neurodetect.assessment.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DatabaseFailureEnvelopeTests {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new FailingDatabaseController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.addFilter(new CorrelationIdFilter())
				.build();
	}

	@Test
	void databaseConnectivityFailureReturnsSafeServiceUnavailableEnvelope() throws Exception {
		mockMvc.perform(get("/test/database-failure")
					.header(CorrelationIdFilter.HEADER_NAME, "database-failure-test"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value("Assessment storage is temporarily unavailable."))
				.andExpect(jsonPath("$.correlationId").value("database-failure-test"));
	}

	@RestController
	private static class FailingDatabaseController {

		@GetMapping("/test/database-failure")
		void fail() {
			throw new CannotCreateTransactionException("Synthetic test-only connection failure");
		}
	}
}
