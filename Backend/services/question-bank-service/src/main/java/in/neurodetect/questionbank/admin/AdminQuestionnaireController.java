package in.neurodetect.questionbank.admin;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionDetail;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionnaireDetail;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.AdminQuestionnaireSummary;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateQuestionnaireRequest;
import in.neurodetect.questionbank.admin.AdminQuestionnaireDtos.CreateVersionRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/questionnaires")
public class AdminQuestionnaireController {

	private final QuestionnaireAdminService adminService;

	public AdminQuestionnaireController(QuestionnaireAdminService adminService) {
		this.adminService = adminService;
	}

	@GetMapping
	@PreAuthorize("hasRole('ADMIN')")
	public List<AdminQuestionnaireSummary> listAll() {
		return adminService.listQuestionnaires();
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminQuestionnaireDetail getDetail(@PathVariable UUID id) {
		return adminService.getQuestionnaireDetail(id);
	}

	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionnaireDetail> create(
			@Valid @RequestBody CreateQuestionnaireRequest request) {
		AdminQuestionnaireDetail detail = adminService.createQuestionnaire(request);
		return ResponseEntity.created(URI.create("/api/v1/admin/questionnaires/" + detail.id())).body(detail);
	}

	@GetMapping("/{id}/versions")
	@PreAuthorize("hasRole('ADMIN')")
	public AdminQuestionnaireDetail listVersions(@PathVariable UUID id) {
		return adminService.getQuestionnaireDetail(id);
	}

	@PostMapping("/{id}/versions")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionnaireDetail> createVersion(
			@PathVariable UUID id,
			@Valid @RequestBody CreateVersionRequest request) {
		AdminQuestionnaireDetail detail = adminService.createVersion(id, request);
		return ResponseEntity.ok(detail);
	}

	@GetMapping("/{id}/versions/{versionId}/questions")
	@PreAuthorize("hasRole('ADMIN')")
	public List<AdminQuestionDetail> listQuestions(
			@PathVariable UUID id,
			@PathVariable UUID versionId) {
		return adminService.listVersionQuestions(versionId);
	}

	@PostMapping("/{id}/versions/{versionId}/questions")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionDetail> addQuestion(
			@PathVariable UUID id,
			@PathVariable UUID versionId,
			@Valid @RequestBody CreateQuestionRequest request) {
		AdminQuestionDetail question = adminService.addQuestionToVersion(versionId, request);
		return ResponseEntity.created(URI.create("/api/v1/admin/questionnaires/" + id + "/versions/" + versionId + "/questions/" + question.id())).body(question);
	}

	@PutMapping("/{id}/versions/{versionId}/questions/{questionId}/approve")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionDetail> approveQuestion(
			@PathVariable UUID id,
			@PathVariable UUID versionId,
			@PathVariable UUID questionId) {
		return ResponseEntity.ok(adminService.approveQuestion(versionId, questionId));
	}

	@PutMapping("/{id}/versions/{versionId}/publish")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionnaireDetail> publishVersion(
			@PathVariable UUID id,
			@PathVariable UUID versionId) {
		return ResponseEntity.ok(adminService.publishVersion(id, versionId));
	}

	@PutMapping("/{id}/versions/{versionId}/archive")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<AdminQuestionnaireDetail> archiveVersion(
			@PathVariable UUID id,
			@PathVariable UUID versionId) {
		return ResponseEntity.ok(adminService.archiveVersion(id, versionId));
	}
}
