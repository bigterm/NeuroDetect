package in.neurodetect.aimodel.api;

import java.util.UUID;

import in.neurodetect.aimodel.dto.AiModelDtos.AiModelOverviewResponse;
import in.neurodetect.aimodel.dto.AiModelDtos.DatasetView;
import in.neurodetect.aimodel.dto.AiModelDtos.ModelVersionView;
import in.neurodetect.aimodel.dto.AiModelDtos.StartTrainingJobRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.TrainingJobView;
import in.neurodetect.aimodel.service.AiModelService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ai-models")
@PreAuthorize("hasRole('ADMIN')")
public class AiModelController {

	private final AiModelService aiModelService;

	public AiModelController(AiModelService aiModelService) {
		this.aiModelService = aiModelService;
	}

	@GetMapping("/overview")
	public AiModelOverviewResponse overview() {
		return aiModelService.getOverview();
	}

	@PostMapping(path = "/datasets/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<DatasetView> uploadDataset(
			@RequestParam("file") MultipartFile file,
			@RequestParam(name = "name", required = false) String name,
			@RequestParam(name = "consentVerified", defaultValue = "false") boolean consentVerified,
			Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(aiModelService.uploadJsonlDataset(file, name, consentVerified, actor));
	}

	@PostMapping("/datasets/export-overrides")
	public ResponseEntity<DatasetView> exportOverrides(
			@RequestParam(name = "format", defaultValue = "SFT_JSONL") String format,
			Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(aiModelService.exportDoctorOverridesToDataset(format, actor));
	}

	@PostMapping("/datasets/import-inference/{inferenceId}")
	public ResponseEntity<DatasetView> importInference(
			@PathVariable UUID inferenceId,
			Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(aiModelService.importInferenceToDataset(inferenceId, actor));
	}

	@DeleteMapping("/datasets/{datasetId}")
	public ResponseEntity<Void> deleteDataset(@PathVariable UUID datasetId, Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		aiModelService.deleteDataset(datasetId, actor);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/training-jobs")
	public ResponseEntity<TrainingJobView> startTraining(
			@Valid @RequestBody StartTrainingJobRequest request,
			Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(aiModelService.startTrainingJob(request, actor));
	}

	@PostMapping("/versions/{versionId}/promote")
	public ModelVersionView promote(@PathVariable UUID versionId, Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return aiModelService.promoteVersion(versionId, actor);
	}

	@PostMapping("/versions/{versionId}/shadow")
	public ModelVersionView enableShadow(@PathVariable UUID versionId, Authentication auth) {
		String actor = auth != null ? auth.getName() : "ADMIN";
		return aiModelService.setShadowVersion(versionId, actor);
	}
}
