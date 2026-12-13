package in.neurodetect.review.api;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

import in.neurodetect.review.dto.ReviewModels.ClinicalReviewDetailResponse;
import in.neurodetect.review.exception.ApiException;
import in.neurodetect.review.service.ClinicalReviewService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reviews/internal")
public class ClinicalReviewInternalController {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";
	private final ClinicalReviewService reviewService;
	private final byte[] expectedKey;

	public ClinicalReviewInternalController(
			ClinicalReviewService reviewService,
			@Value("${neurodetect.internal.api-key:case-service-internal-secret-2026}") String apiKey) {
		this.reviewService = reviewService;
		this.expectedKey = apiKey == null ? new byte[0] : apiKey.getBytes(StandardCharsets.UTF_8);
	}

	@GetMapping("/{id}")
	public ResponseEntity<ClinicalReviewDetailResponse> getReviewInternal(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@PathVariable UUID id) {
		verifyServiceKey(serviceKey);
		return ResponseEntity.ok(reviewService.getReviewInternal(id));
	}

	@GetMapping("/case/{caseId}")
	public ResponseEntity<ClinicalReviewDetailResponse> getReviewInternalByCase(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@PathVariable UUID caseId) {
		verifyServiceKey(serviceKey);
		return ResponseEntity.ok(reviewService.getReviewInternalByCase(caseId));
	}

	private void verifyServiceKey(String suppliedKey) {
		byte[] supplied = suppliedKey == null ? new byte[0] : suppliedKey.getBytes(StandardCharsets.UTF_8);
		if (expectedKey.length == 0 || supplied.length == 0 || !MessageDigest.isEqual(expectedKey, supplied)) {
			throw new ApiException("UNAUTHORIZED_INTERNAL_CALL", "Valid service key required.", HttpStatus.UNAUTHORIZED);
		}
	}
}
