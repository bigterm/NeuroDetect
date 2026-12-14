package in.neurodetect.report.api;

import java.util.List;
import java.util.UUID;

import in.neurodetect.report.dto.ReportModels.GenerateReportRequest;
import in.neurodetect.report.dto.ReportModels.ReportSummaryResponse;
import in.neurodetect.report.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReportController {

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	@PostMapping("/reports")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR', 'ADMIN')")
	public ResponseEntity<ReportSummaryResponse> generateReport(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody GenerateReportRequest request) {
		ReportSummaryResponse response = reportService.requestReportGeneration(jwt, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@GetMapping("/reports/admin")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<List<ReportSummaryResponse>> listAdminReports() {
		return ResponseEntity.ok(reportService.listAdminReports());
	}

	@GetMapping("/reports/{id}")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR', 'ADMIN')")
	public ResponseEntity<ReportSummaryResponse> getReport(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return ResponseEntity.ok(reportService.getReport(jwt, id));
	}

	@GetMapping("/reports/{id}/download")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR')")
	public ResponseEntity<Resource> downloadReport(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		ReportSummaryResponse summary = reportService.getReport(jwt, id);
		Resource resource = reportService.downloadReport(jwt, id);

		String filename = "NeuroDetect-Summary-" + summary.reportReference() + ".pdf";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
				.header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
				.contentType(MediaType.APPLICATION_PDF)
				.body(resource);
	}

	@GetMapping("/cases/{caseId}/reports")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR', 'ADMIN')")
	public ResponseEntity<List<ReportSummaryResponse>> getCaseReports(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID caseId) {
		return ResponseEntity.ok(reportService.getCaseReports(jwt, caseId));
	}

	@GetMapping("/reports/case/{caseId}")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR', 'ADMIN')")
	public ResponseEntity<List<ReportSummaryResponse>> getReportsByCase(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID caseId) {
		return ResponseEntity.ok(reportService.getCaseReports(jwt, caseId));
	}

	@PostMapping("/reports/{id}/retry")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ReportSummaryResponse> retryReport(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return ResponseEntity.ok(reportService.retryReport(jwt, id));
	}
}
