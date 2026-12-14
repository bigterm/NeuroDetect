package in.neurodetect.aimodel.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.aimodel.dto.AiModelDtos.AiModelOverviewResponse;
import in.neurodetect.aimodel.dto.AiModelDtos.ModelVersionView;
import in.neurodetect.aimodel.dto.AiModelDtos.ScreeningPredictResponse;
import in.neurodetect.aimodel.security.SecurityConfig;
import in.neurodetect.aimodel.service.AiModelService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AiModelController.class, AiModelInternalController.class})
@Import(SecurityConfig.class)
class AiModelControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AiModelService aiModelService;

	@MockitoBean
	private JwtDecoder jwtDecoder;

	@Test
	void adminOverviewRejectsNonAdminRole() throws Exception {
		mockMvc.perform(get("/api/v1/ai-models/overview"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void adminOverviewReturnsLiveModelAndStats() throws Exception {
		ModelVersionView live = new ModelVersionView(
				UUID.randomUUID(), "qwen3:4b", "qwen3:4b", "LIVE", "READY",
				0.81, 0.76, 0.84, true, 0, "Baseline", "SYSTEM", Instant.now(), Instant.now());
		when(aiModelService.getOverview()).thenReturn(new AiModelOverviewResponse(
				live, null, 1, 25, 4, 1, 0.75, 2, 0, List.of(live), List.of(), List.of(), List.of()));

		mockMvc.perform(get("/api/v1/ai-models/overview")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.liveModel.modelTag").value("qwen3:4b"))
				.andExpect(jsonPath("$.doctorAgreementRate").value(0.75));
	}

	@Test
	void internalPredictRequiresValidServiceKey() throws Exception {
		String body = """
				{"assessmentId":"11111111-1111-1111-1111-111111111111","childAgeMonths":60,"language":"en","catAsdProb":0.85,"catAdhdProb":0.05,"catBothProb":0.05,"catHealthyProb":0.05}
				""";
		mockMvc.perform(post("/api/v1/internal/ai-models/predict")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isForbidden());

		when(aiModelService.predictWithLiveModel(any()))
				.thenReturn(new ScreeningPredictResponse("qwen3:4b", "ASD", 0.85, "Live prediction", false, "Not a diagnosis"));

		mockMvc.perform(post("/api/v1/internal/ai-models/predict")
						.header(AiModelInternalController.SERVICE_KEY_HEADER, "ai-model-internal-secret-2026")
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.servedByModelTag").value("qwen3:4b"))
				.andExpect(jsonPath("$.predictedCategory").value("ASD"));
	}
}
