package in.neurodetect.assessment.multimodal;

import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.multimodal.MultimodalModels.MultimodalAssessmentOverview;
import in.neurodetect.assessment.multimodal.MultimodalModels.NormalizedModalityOutput;
import in.neurodetect.assessment.screening.ScreeningDtos.NextQuestionResponse;
import in.neurodetect.assessment.screening.ScreeningDtos.StartScreeningSessionRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.SubmitResponseRequest;
import in.neurodetect.assessment.screening.ScreeningSessionService;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class MultimodalOrchestrationIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ScreeningSessionService sessionService;

	@Autowired
	private MultimodalOrchestrationService multimodalService;

	@Test
	@WithMockUser(username = "parent-user-456", roles = {"PARENT"})
	void testMultimodalOverviewContainsNormalizedContractAndNoFabricatedScore() throws Exception {
		UUID patientId = UUID.randomUUID();
		var session = sessionService.startSession(new StartScreeningSessionRequest(
				patientId, "DEV-SYNTHETIC-ADAPTIVE", 1, "CAREGIVER", 36, "Delhi", Set.of(PresentingConcern.SOCIAL_COMMUNICATION)));
		UUID sessionId = session.id();

		// Fetch valid question
		NextQuestionResponse nextQ = sessionService.getNextQuestion(sessionId);
		if (nextQ.questionId() != null) {
			sessionService.saveOrUpdateResponse(sessionId, nextQ.questionId(),
					new SubmitResponseRequest("YES", "Yes, points at objects", "SPEECH_CONFIRMED", UUID.randomUUID().toString()));
		}

		// Complete the session
		sessionService.completeSession(sessionId);

		// Build overview directly
		MultimodalAssessmentOverview overview = multimodalService.buildMultimodalOverview(sessionId);
		assertThat(overview).isNotNull();
		assertThat(overview.assessmentId()).isEqualTo(sessionId);
		assertThat(overview.patientId()).isEqualTo(patientId);
		assertThat(overview.hasCombinedRiskScore()).isFalse();
		assertThat(overview.combinedRiskScore()).isNull();
		assertThat(overview.combinedInterpretation()).isEqualTo("SEPARATE_MODALITY_FINDINGS");

		// Verify modalities present
		assertThat(overview.modalities()).hasSize(6);

		NormalizedModalityOutput qMod = overview.modalities().stream()
				.filter(m -> "QUESTIONNAIRE".equals(m.modality()))
				.findFirst()
				.orElseThrow();
		assertThat(qMod.status()).isEqualTo("COMPLETED");
		assertThat(qMod.outputs()).containsKey("score");

		NormalizedModalityOutput audioBio = overview.modalities().stream()
				.filter(m -> "AUDIO_BIOMARKER".equals(m.modality()))
				.findFirst()
				.orElseThrow();
		assertThat(audioBio.status()).isEqualTo("UNAVAILABLE");
		assertThat(audioBio.limitations().get(0)).contains("Acoustic vocal biomarker analysis");

		NormalizedModalityOutput videoMod = overview.modalities().stream()
				.filter(m -> "BEHAVIORAL_VIDEO".equals(m.modality()))
				.findFirst()
				.orElseThrow();
		assertThat(videoMod.status()).isEqualTo("UNAVAILABLE");
		assertThat(videoMod.limitations().get(0)).contains("Computer vision / video");

		// Test REST endpoints
		mockMvc.perform(get("/api/v1/screenings/sessions/{id}/multimodal", sessionId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(sessionId.toString()))
				.andExpect(jsonPath("$.hasCombinedRiskScore").value(false))
				.andExpect(jsonPath("$.combinedInterpretation").value("SEPARATE_MODALITY_FINDINGS"))
				.andExpect(jsonPath("$.modalities.length()").value(6));

		mockMvc.perform(get("/api/v1/doctor/screenings/{sessionId}/multimodal", sessionId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assessmentId").value(sessionId.toString()));
	}
}
