package in.neurodetect.assessment.screening;

import java.net.URI;
import java.util.UUID;

import in.neurodetect.assessment.screening.ScreeningDtos.NextQuestionResponse;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningResponseDto;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningResultDto;
import in.neurodetect.assessment.screening.ScreeningDtos.ScreeningSessionResponse;
import in.neurodetect.assessment.screening.ScreeningDtos.StartScreeningSessionRequest;
import in.neurodetect.assessment.screening.ScreeningDtos.SubmitResponseRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/screenings/sessions")
public class ScreeningSessionController {

	private final ScreeningSessionService screeningSessionService;

	public ScreeningSessionController(ScreeningSessionService screeningSessionService) {
		this.screeningSessionService = screeningSessionService;
	}

	@PostMapping
	public ResponseEntity<ScreeningSessionResponse> startSession(
			@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody StartScreeningSessionRequest request) {
		ScreeningSessionResponse session = screeningSessionService.startSession(jwt, request);
		return ResponseEntity.created(URI.create("/api/v1/screenings/sessions/" + session.id())).body(session);
	}

	@GetMapping("/{id}")
	public ScreeningSessionResponse getSession(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return screeningSessionService.getSession(jwt, id);
	}

	@GetMapping("/{id}/next-question")
	public NextQuestionResponse getNextQuestion(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return screeningSessionService.getNextQuestion(jwt, id);
	}

	@PutMapping("/{id}/responses/{questionId}")
	public ResponseEntity<ScreeningResponseDto> saveResponse(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id,
			@PathVariable String questionId,
			@Valid @RequestBody SubmitResponseRequest request) {
		ScreeningResponseDto dto = screeningSessionService.saveOrUpdateResponse(jwt, id, questionId, request);
		return ResponseEntity.ok(dto);
	}

	@PostMapping("/{id}/complete")
	public ResponseEntity<ScreeningResultDto> completeSession(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		ScreeningResultDto result = screeningSessionService.completeSession(jwt, id);
		return ResponseEntity.ok(result);
	}

	@GetMapping("/{id}/result")
	public ScreeningResultDto getResult(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID id) {
		return screeningSessionService.getResult(jwt, id);
	}
}
