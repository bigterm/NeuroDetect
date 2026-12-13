package in.neurodetect.assessment.multimodal;

import java.util.UUID;

import in.neurodetect.assessment.multimodal.MultimodalModels.MultimodalAssessmentOverview;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MultimodalController {

	private final MultimodalOrchestrationService orchestrationService;

	public MultimodalController(MultimodalOrchestrationService orchestrationService) {
		this.orchestrationService = orchestrationService;
	}

	@GetMapping("/api/v1/screenings/sessions/{id}/multimodal")
	@PreAuthorize("hasAnyRole('PARENT', 'DOCTOR', 'ADMIN')")
	public ResponseEntity<MultimodalAssessmentOverview> getSessionMultimodalOverview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return ResponseEntity.ok(orchestrationService.buildMultimodalOverview(jwt, id));
	}

	@GetMapping("/api/v1/doctor/screenings/{sessionId}/multimodal")
	@PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
	public ResponseEntity<MultimodalAssessmentOverview> getDoctorMultimodalOverview(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID sessionId) {
		return ResponseEntity.ok(orchestrationService.buildMultimodalOverview(jwt, sessionId));
	}
}
