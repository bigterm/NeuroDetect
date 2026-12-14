package in.neurodetect.questionbank.admin;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionMetrics;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionPage;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.AdminQuestionRow;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.CreateAdminQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.ExportPdfRequest;
import in.neurodetect.questionbank.admin.AdminQuestionDtos.UpdateAdminQuestionRequest;
import in.neurodetect.questionbank.importer.MultilingualV2DatasetImporter;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/questions")
public class AdminQuestionController {

	private final AdminQuestionService adminQuestionService;
	private final MultilingualV2DatasetImporter v2DatasetImporter;

	public AdminQuestionController(
			AdminQuestionService adminQuestionService,
			MultilingualV2DatasetImporter v2DatasetImporter) {
		this.adminQuestionService = adminQuestionService;
		this.v2DatasetImporter = v2DatasetImporter;
	}

	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	public AdminQuestionPage listQuestions(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "25") int size,
			@RequestParam(required = false) String search,
			@RequestParam(required = false) String category,
			@RequestParam(required = false) String domain,
			@RequestParam(required = false) String status,
			@RequestParam(defaultValue = "en") String language) {
		return adminQuestionService.listQuestions(page, size, search, category, domain, status, language);
	}

	@GetMapping("/metrics")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminQuestionMetrics getMetrics() {
		return adminQuestionService.getMetrics();
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminQuestionRow getQuestion(@PathVariable UUID id) {
		return adminQuestionService.getQuestion(id);
	}

	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> createQuestion(
			@Valid @RequestBody CreateAdminQuestionRequest request) {
		AdminQuestionRow created = adminQuestionService.createQuestion(request);
		return ResponseEntity.created(URI.create("/api/v1/admin/questions/" + created.id())).body(created);
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> updateQuestion(
			@PathVariable UUID id,
			@Valid @RequestBody UpdateAdminQuestionRequest request) {
		return ResponseEntity.ok(adminQuestionService.updateQuestion(id, request));
	}

	@PostMapping("/{id}/archive")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> archiveQuestion(@PathVariable UUID id) {
		return ResponseEntity.ok(adminQuestionService.archiveQuestion(id));
	}

	@PostMapping("/{id}/restore")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> restoreQuestion(@PathVariable UUID id) {
		return ResponseEntity.ok(adminQuestionService.restoreQuestion(id));
	}

	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteQuestion(@PathVariable UUID id) {
		adminQuestionService.deleteQuestion(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/publish")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> publishQuestion(@PathVariable UUID id) {
		return ResponseEntity.ok(adminQuestionService.publishQuestion(id));
	}

	@PostMapping("/{id}/approve")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionRow> approveQuestion(
			@PathVariable UUID id,
			@RequestParam(defaultValue = "ADMIN") String reviewerId,
			@RequestParam(defaultValue = "Institutional Administrator") String reviewerName,
			@RequestParam(required = false) String comments) {
		return ResponseEntity.ok(adminQuestionService.approveQuestion(id, reviewerId, reviewerName, comments));
	}

	@PostMapping("/export")
	@PreAuthorize("hasRole('ADMIN')")
	public List<AdminQuestionRow> exportQuestions(@RequestBody(required = false) ExportPdfRequest request) {
		String category = request != null ? request.category() : null;
		String language = request != null ? request.language() : "en";
		String status = request != null ? request.status() : null;
		return adminQuestionService.exportQuestions(category, language, status);
	}

	@PostMapping("/import-v2")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<MultilingualV2DatasetImporter.V2ImportReport> importV2Dataset() {
		return ResponseEntity.ok(v2DatasetImporter.importBundledDataset());
	}
}
