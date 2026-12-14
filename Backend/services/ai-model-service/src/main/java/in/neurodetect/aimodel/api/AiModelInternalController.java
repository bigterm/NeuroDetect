package in.neurodetect.aimodel.api;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import in.neurodetect.aimodel.dto.AiModelDtos.DoctorFeedbackIngestRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.DoctorFeedbackView;
import in.neurodetect.aimodel.dto.AiModelDtos.ScreeningPredictRequest;
import in.neurodetect.aimodel.dto.AiModelDtos.ScreeningPredictResponse;
import in.neurodetect.aimodel.service.AiModelService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/internal/ai-models")
public class AiModelInternalController {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final AiModelService aiModelService;
	private final String expectedServiceKey;

	public AiModelInternalController(
			AiModelService aiModelService,
			@Value("${ai-model.service-key:ai-model-internal-secret-2026}") String expectedServiceKey) {
		this.aiModelService = aiModelService;
		this.expectedServiceKey = expectedServiceKey;
	}

	@PostMapping("/doctor-feedback")
	public ResponseEntity<DoctorFeedbackView> ingestDoctorFeedback(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String key,
			@Valid @RequestBody DoctorFeedbackIngestRequest request) {
		verifyKey(key);
		return ResponseEntity.status(HttpStatus.CREATED).body(aiModelService.recordDoctorFeedback(request));
	}

	@PostMapping("/predict")
	public ScreeningPredictResponse predict(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String key,
			@Valid @RequestBody ScreeningPredictRequest request) {
		verifyKey(key);
		return aiModelService.predictWithLiveModel(request);
	}

	private void verifyKey(String provided) {
		if (provided == null || expectedServiceKey == null || expectedServiceKey.isBlank()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid internal service key.");
		}
		boolean match = MessageDigest.isEqual(
				provided.getBytes(StandardCharsets.UTF_8),
				expectedServiceKey.getBytes(StandardCharsets.UTF_8));
		if (!match) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid internal service key.");
		}
	}
}
