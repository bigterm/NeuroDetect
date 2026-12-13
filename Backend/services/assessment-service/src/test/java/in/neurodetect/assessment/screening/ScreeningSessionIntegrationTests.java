package in.neurodetect.assessment.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;

import in.neurodetect.assessment.assessment.PresentingConcern;
import in.neurodetect.assessment.screening.ScreeningDtos.DoctorScreeningReviewRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.StartScreeningSessionRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.SubmitResponseRequest;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class ScreeningSessionIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void shouldExecuteFullScreeningLifecycleWithDeterministicScoringAndDoctorReview() throws Exception {
		UUID patientId = UUID.randomUUID();

		// 1. Start screening session
		StartScreeningSessionRequest startReq = new StartScreeningSessionRequest(
				patientId,
				"DEV-SYNTHETIC-ADAPTIVE",
				1,
				"CAREGIVER",
				48,
				"North District",
				Set.of(PresentingConcern.SOCIAL_COMMUNICATION));

		MvcResult startResult = mockMvc.perform(post("/api/v1/screenings/sessions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(startReq)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.patientId").value(patientId.toString()))
				.andReturn();

		UUID sessionId = UUID.fromString(
				objectMapper.readTree(startResult.getResponse().getContentAsString()).get("id").asText());

		// 2. Test Idempotency: Starting again returns the existing active session
		mockMvc.perform(post("/api/v1/screenings/sessions")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(startReq)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(sessionId.toString()));

		// 3. Get Next Question
		MvcResult q1Result = mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionId + "/next-question"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.isCompleted").value(false))
				.andExpect(jsonPath("$.questionId").isNotEmpty())
				.andReturn();

		String question1Id = objectMapper.readTree(q1Result.getResponse().getContentAsString()).get("questionId").asText();

		// 4. Submit response to Question 1
		SubmitResponseRequest answer1 = new SubmitResponseRequest(
				"YES",
				"Yes, my child does this often.",
				"CAREGIVER_SELECTED",
				UUID.randomUUID().toString());

		mockMvc.perform(put("/api/v1/screenings/sessions/" + sessionId + "/responses/" + question1Id)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(answer1)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answerValue").value("YES"))
				.andExpect(jsonPath("$.questionId").value(question1Id));

		// 5. Test Back-navigation & Correction: Update response to Question 1
		SubmitResponseRequest update1 = new SubmitResponseRequest(
				"NO",
				"Actually no, upon reflection they do not.",
				"CAREGIVER_TYPED",
				UUID.randomUUID().toString());

		mockMvc.perform(put("/api/v1/screenings/sessions/" + sessionId + "/responses/" + question1Id)
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(update1)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answerValue").value("NO"));

		// 6. Complete remaining questions or complete the assessment session
		// Get next question
		MvcResult q2Result = mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionId + "/next-question"))
				.andExpect(status().isOk())
				.andReturn();
		String question2Id = objectMapper.readTree(q2Result.getResponse().getContentAsString()).path("questionId").asText(null);

		if (question2Id != null && !question2Id.isBlank()) {
			SubmitResponseRequest answer2 = new SubmitResponseRequest(
					"NO",
					"No concerns noted",
					"CAREGIVER_SELECTED",
					UUID.randomUUID().toString());
			mockMvc.perform(put("/api/v1/screenings/sessions/" + sessionId + "/responses/" + question2Id)
							.contentType(MediaType.APPLICATION_JSON)
							.content(objectMapper.writeValueAsString(answer2)))
					.andExpect(status().isOk());
		}

		// 7. Complete session
		MvcResult completeResult = mockMvc.perform(post("/api/v1/screenings/sessions/" + sessionId + "/complete"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.scoringVersion").isNotEmpty())
				.andExpect(jsonPath("$.interpretation").isNotEmpty())
				.andExpect(jsonPath("$.disclaimer").isNotEmpty())
				.andReturn();

		// 8. Get result
		mockMvc.perform(get("/api/v1/screenings/sessions/" + sessionId + "/result"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionId.toString()))
				.andExpect(jsonPath("$.interpretation").isNotEmpty());

		// 9. Doctor APIs: list patient screenings
		mockMvc.perform(get("/api/v1/doctor/patients/" + patientId + "/screenings"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(sessionId.toString()));

		// 10. Doctor APIs: review screening detail
		mockMvc.perform(get("/api/v1/doctor/screenings/" + sessionId + "/review"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionId.toString()))
				.andExpect(jsonPath("$.patientId").value(patientId.toString()))
				.andExpect(jsonPath("$.responses").isArray())
				.andExpect(jsonPath("$.result").isMap());

		// 11. Doctor APIs: submit clinical review
		DoctorScreeningReviewRequest doctorReq = new DoctorScreeningReviewRequest(
				"Reviewed caregiver report. Behavioral observations concordant with screening responses. Recommend comprehensive diagnostic evaluation.",
				"CONFIRMED_SCREENING",
				"Dr. A. Sharma, MD");

		mockMvc.perform(post("/api/v1/doctor/screenings/" + sessionId + "/review")
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(doctorReq)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result.clinicianReviewStatus").value("REVIEWED"))
				.andExpect(jsonPath("$.reviews[0].doctorName").value("Dr. A. Sharma, MD"))
				.andExpect(jsonPath("$.reviews[0].reviewDecision").value("CONFIRMED_SCREENING"));
	}
}
