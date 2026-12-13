package in.neurodetect.review.api;

import java.util.List;
import java.util.UUID;

import in.neurodetect.review.dto.ReviewModels.ApproveReviewRequest;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewDetailResponse;
import in.neurodetect.review.dto.ReviewModels.ClinicalReviewSummaryResponse;
import in.neurodetect.review.dto.ReviewModels.ReleaseReviewRequest;
import in.neurodetect.review.dto.ReviewModels.RequestInformationRequest;
import in.neurodetect.review.dto.ReviewModels.ReturnReviewRequest;
import in.neurodetect.review.dto.ReviewModels.ReviewHistoryItem;
import in.neurodetect.review.dto.ReviewModels.SaveNotesRequest;
import in.neurodetect.review.dto.ReviewModels.StartReviewRequest;
import in.neurodetect.review.dto.ReviewModels.SubmitReviewRequest;
import in.neurodetect.review.service.ClinicalReviewService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reviews")
public class ClinicalReviewController {

	private final ClinicalReviewService reviewService;

	public ClinicalReviewController(ClinicalReviewService reviewService) {
		this.reviewService = reviewService;
	}

	@PostMapping
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> startReview(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody StartReviewRequest request) {
		return ResponseEntity.ok(reviewService.startReview(jwt, request));
	}

	@GetMapping("/{id}")
	public ResponseEntity<ClinicalReviewDetailResponse> getReview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return ResponseEntity.ok(reviewService.getReview(jwt, id));
	}

	@GetMapping("/case/{caseId}")
	public ResponseEntity<ClinicalReviewDetailResponse> getReviewByCase(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID caseId) {
		return ResponseEntity.ok(reviewService.getReviewByCase(jwt, caseId));
	}

	@GetMapping("/my")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<List<ClinicalReviewSummaryResponse>> getMyReviews(
			@AuthenticationPrincipal Jwt jwt) {
		return ResponseEntity.ok(reviewService.getMyReviews(jwt));
	}

	@PutMapping("/{id}/notes")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> saveNotes(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody SaveNotesRequest request) {
		return ResponseEntity.ok(reviewService.saveNotes(jwt, id, request));
	}

	@PostMapping("/{id}/request-information")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> requestInformation(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody RequestInformationRequest request) {
		return ResponseEntity.ok(reviewService.requestInformation(jwt, id, request));
	}

	@PostMapping("/{id}/submit")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> submitReview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody SubmitReviewRequest request) {
		return ResponseEntity.ok(reviewService.submitReview(jwt, id, request));
	}

	@PostMapping("/{id}/approve")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> approveReview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody ApproveReviewRequest request) {
		return ResponseEntity.ok(reviewService.approveReview(jwt, id, request));
	}

	@PostMapping("/{id}/return")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> returnReview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody ReturnReviewRequest request) {
		return ResponseEntity.ok(reviewService.returnReview(jwt, id, request));
	}

	@PostMapping("/{id}/release")
	@PreAuthorize("hasRole('DOCTOR')")
	public ResponseEntity<ClinicalReviewDetailResponse> releaseReview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody ReleaseReviewRequest request) {
		return ResponseEntity.ok(reviewService.releaseReview(jwt, id, request));
	}

	@GetMapping("/{id}/history")
	public ResponseEntity<List<ReviewHistoryItem>> getReviewHistory(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return ResponseEntity.ok(reviewService.getReviewHistory(jwt, id));
	}
}
