package in.neurodetect.review.api;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import in.neurodetect.review.domain.ReviewStatus;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewDetailResponse;
import in.neurodetect.review.dto.ReviewModels.SaveNotesRequest;
import in.neurodetect.review.dto.ReviewModels.StartReviewRequest;
import in.neurodetect.review.service.ClinicalReviewService;
import in.neurodetect.review.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class ClinicalReviewApiIntegrationTests extends PostgreSqlIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@MockitoBean
	private ClinicalReviewService reviewService;

	private final UUID reviewId = UUID.randomUUID();
	private final UUID caseId = UUID.randomUUID();
	private final UUID assessmentId = UUID.randomUUID();

	@Test
	void startReview_asDoctor_returnsOk() throws Exception {
		ClinicalReviewDetailResponse response = new ClinicalReviewDetailResponse(
				reviewId,
				caseId,
				assessmentId,
				"doctor-sub-1",
				ReviewStatus.IN_PROGRESS,
				0L,
				Instant.now(),
				Instant.now(),
				null,
				null,
				null,
				null,
				null,
				null,
				Collections.emptyList());

		Mockito.when(reviewService.startReview(any(Jwt.class), any(StartReviewRequest.class)))
				.thenReturn(response);

		StartReviewRequest req = new StartReviewRequest(caseId);

		mockMvc.perform(post("/api/v1/reviews")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DOCTOR")))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(reviewId.toString()))
				.andExpect(jsonPath("$.reviewStatus").value("IN_PROGRESS"));
	}

	@Test
	void startReview_asParent_isForbidden() throws Exception {
		StartReviewRequest req = new StartReviewRequest(caseId);

		mockMvc.perform(post("/api/v1/reviews")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PARENT")))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isForbidden());
	}

	@Test
	void saveNotes_asDoctor_returnsUpdatedReview() throws Exception {
		ClinicalReviewDetailResponse response = new ClinicalReviewDetailResponse(
				reviewId,
				caseId,
				assessmentId,
				"doctor-sub-1",
				ReviewStatus.IN_PROGRESS,
				1L,
				Instant.now(),
				Instant.now(),
				null,
				null,
				null,
				null,
				"Updated clinician observations.",
				Instant.now(),
				Collections.emptyList());

		Mockito.when(reviewService.saveNotes(any(Jwt.class), eq(reviewId), any(SaveNotesRequest.class)))
				.thenReturn(response);

		SaveNotesRequest req = new SaveNotesRequest("Updated clinician observations.", 0L);

		mockMvc.perform(put("/api/v1/reviews/" + reviewId + "/notes")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DOCTOR")))
						.contentType(MediaType.APPLICATION_JSON)
						.content(objectMapper.writeValueAsString(req)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currentNoteText").value("Updated clinician observations."))
				.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void internalReviewEndpoint_requiresServiceKey() throws Exception {
		ClinicalReviewDetailResponse response = new ClinicalReviewDetailResponse(
				reviewId,
				caseId,
				assessmentId,
				"doctor-sub-1",
				ReviewStatus.APPROVED,
				2L,
				Instant.now(),
				Instant.now(),
				Instant.now(),
				"doctor-sub-1",
				null,
				null,
				"Approved notes.",
				Instant.now(),
				Collections.emptyList());

		Mockito.when(reviewService.getReviewInternal(reviewId)).thenReturn(response);

		// Without header -> 401
		mockMvc.perform(get("/api/v1/reviews/internal/" + reviewId))
				.andExpect(status().isUnauthorized());

		// With wrong header -> 401
		mockMvc.perform(get("/api/v1/reviews/internal/" + reviewId)
						.header("X-NeuroDetect-Service-Key", "wrong-secret"))
				.andExpect(status().isUnauthorized());

		// With valid key -> 200
		mockMvc.perform(get("/api/v1/reviews/internal/" + reviewId)
						.header("X-NeuroDetect-Service-Key", "test-internal-key-review"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(reviewId.toString()))
				.andExpect(jsonPath("$.reviewStatus").value("APPROVED"));
	}
}
