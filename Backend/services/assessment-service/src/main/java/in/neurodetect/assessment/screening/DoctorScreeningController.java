package in.neurodetect.assessment.screening;

import java.util.List;
import java.util.UUID;

import in.neurodetect.assessment.screening.ScreeningDtos.DoctorScreeningReviewDetailDto;
import in.neurodetect.assessment.screening.ScreeningDtos.DoctorScreeningReviewRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningSessionResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/doctor")
public class DoctorScreeningController {

	private final ScreeningSessionService screeningSessionService;

	public DoctorScreeningController(ScreeningSessionService screeningSessionService) {
		this.screeningSessionService = screeningSessionService;
	}

	@GetMapping("/patients/{patientId}/screenings")
	@PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
	public List<ScreeningSessionResponse> listPatientScreenings(@PathVariable UUID patientId) {
		return screeningSessionService.listPatientScreenings(patientId);
	}

	@GetMapping("/screenings/{sessionId}/review")
	@PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
	public DoctorScreeningReviewDetailDto getReviewDetail(@PathVariable UUID sessionId) {
		return screeningSessionService.getDoctorReviewDetail(sessionId);
	}

	@PostMapping("/screenings/{sessionId}/review")
	@PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
	public ResponseEntity<DoctorScreeningReviewDetailDto> submitReview(
			@PathVariable UUID sessionId,
			Authentication authentication,
			@Valid @RequestBody DoctorScreeningReviewRequest request) {
		String doctorRef = extractDoctorRef(authentication);
		DoctorScreeningReviewDetailDto dto = screeningSessionService.submitDoctorReview(sessionId, doctorRef, request);
		return ResponseEntity.ok(dto);
	}

	private String extractDoctorRef(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
			return jwt.getSubject();
		}
		return authentication != null ? authentication.getName() : "DOCTOR_REVIEWER";
	}
}
