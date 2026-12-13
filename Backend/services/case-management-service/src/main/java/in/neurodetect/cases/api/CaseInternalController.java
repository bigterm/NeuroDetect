package in.neurodetect.cases.api;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import in.neurodetect.cases.domain.CaseRecord;
import in.neurodetect.cases.dto.CaseModels.CaseDetailResponse;
import in.neurodetect.cases.dto.CaseModels.CaseSummaryResponse;
import in.neurodetect.cases.dto.CaseModels.CreateCaseRequest;
import in.neurodetect.cases.exception.ApiException;
import in.neurodetect.cases.service.CaseService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cases/internal")
public class CaseInternalController {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";
	private final CaseService caseService;
	private final byte[] expectedKey;

	public CaseInternalController(
			CaseService caseService,
			@Value("${neurodetect.internal.api-key:case-service-internal-secret-2026}") String apiKey) {
		this.caseService = caseService;
		this.expectedKey = apiKey == null ? new byte[0] : apiKey.getBytes(StandardCharsets.UTF_8);
	}

	@PostMapping
	public ResponseEntity<CaseSummaryResponse> createOrGetCase(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@Valid @RequestBody CreateCaseRequest request) {
		verifyServiceKey(serviceKey);
		CaseRecord record = caseService.createOrGetCase(request, "INTERNAL_SERVICE");
		CaseSummaryResponse response = new CaseSummaryResponse(
				record.getId(),
				record.getCaseReference(),
				record.getAssessmentId(),
				record.getSubmissionReference(),
				record.getChildReference(),
				record.getCaregiverReference(),
				record.getStatus(),
				record.getCreatedAt(),
				record.getUpdatedAt(),
				null,
				null);
		return ResponseEntity.ok(response);
	}

	@GetMapping("/{id}")
	public ResponseEntity<CaseDetailResponse> getCaseInternal(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@PathVariable UUID id) {
		verifyServiceKey(serviceKey);
		return ResponseEntity.ok(caseService.caseDetailInternal(id));
	}

	@GetMapping("/by-assessment/{assessmentId}")
	public ResponseEntity<CaseDetailResponse> getCaseByAssessmentInternal(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@PathVariable UUID assessmentId) {
		verifyServiceKey(serviceKey);
		return ResponseEntity.ok(caseService.caseDetailByAssessmentInternal(assessmentId));
	}

	private void verifyServiceKey(String suppliedKey) {
		byte[] supplied = suppliedKey == null ? new byte[0] : suppliedKey.getBytes(StandardCharsets.UTF_8);
		if (expectedKey.length == 0 || supplied.length == 0 || !MessageDigest.isEqual(expectedKey, supplied)) {
			throw new ApiException(
					"SERVICE_AUTHORIZATION_REQUIRED",
					"Service authorization is required for internal case management operations.",
					HttpStatus.FORBIDDEN);
		}
	}
}
