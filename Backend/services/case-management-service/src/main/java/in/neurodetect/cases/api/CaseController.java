package in.neurodetect.cases.api;

import java.util.List;
import java.util.UUID;

import in.neurodetect.cases.domain.CaseStatus;
import in.neurodetect.cases.dto.CaseModels.CaseDetailResponse;
import in.neurodetect.cases.dto.CaseModels.CaseStatusHistoryItem;
import in.neurodetect.cases.dto.CaseModels.CaseSummaryResponse;
import in.neurodetect.cases.dto.CaseModels.PagedResult;
import in.neurodetect.cases.dto.CaseModels.UpdateCaseStatusRequest;
import in.neurodetect.cases.service.CaseService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cases")
public class CaseController {

	private final CaseService caseService;

	public CaseController(CaseService caseService) {
		this.caseService = caseService;
	}

	@GetMapping("/my")
	@PreAuthorize("hasRole('PARENT')")
	public List<CaseSummaryResponse> parentCases(@AuthenticationPrincipal Jwt jwt) {
		return caseService.parentCases(jwt);
	}

	@GetMapping("/assigned")
	@PreAuthorize("hasRole('DOCTOR')")
	public List<CaseSummaryResponse> doctorCases(@AuthenticationPrincipal Jwt jwt) {
		return caseService.doctorCases(jwt);
	}

	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	public PagedResult<CaseSummaryResponse> adminCases(
			@RequestParam(required = false) CaseStatus status,
			@RequestParam(required = false) String search,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return caseService.adminCases(status, search, page, size);
	}

	@GetMapping("/{id}")
	public CaseDetailResponse caseDetail(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return caseService.caseDetail(jwt, id);
	}

	@GetMapping("/{id}/history")
	public List<CaseStatusHistoryItem> caseHistory(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return caseService.caseHistory(jwt, id);
	}

	@PatchMapping("/{id}/status")
	@PreAuthorize("hasRole('ADMIN')")
	public CaseDetailResponse updateStatus(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@Valid @RequestBody UpdateCaseStatusRequest request) {
		return caseService.adminUpdateStatus(jwt, id, request);
	}
}
