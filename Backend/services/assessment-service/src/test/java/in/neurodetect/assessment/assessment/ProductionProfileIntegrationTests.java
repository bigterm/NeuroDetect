package in.neurodetect.assessment.assessment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import in.neurodetect.assessment.routing.RoutingPolicyProvider;
import in.neurodetect.assessment.routing.RoutingPolicyUnavailableException;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
@ActiveProfiles(profiles = "production", inheritProfiles = false)
class ProductionProfileIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RoutingPolicyProvider policyProvider;

	@Test
	void syntheticPolicyAndUnauthenticatedAssessmentEndpointsAreBlocked() throws Exception {
		assertThatThrownBy(policyProvider::currentPolicy)
				.isInstanceOf(RoutingPolicyUnavailableException.class);

		mockMvc.perform(post("/api/v1/assessments")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"));
	}
}
