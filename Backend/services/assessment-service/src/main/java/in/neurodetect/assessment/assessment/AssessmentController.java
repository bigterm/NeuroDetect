package in.neurodetect.assessment.assessment;

import java.net.URI;
import java.util.UUID;

import in.neurodetect.assessment.routing.AdaptiveBeliefState;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@Profile("!production")
@RequestMapping("/api/v1/assessments")
public class AssessmentController {

	private final AssessmentService assessmentService;

	public AssessmentController(AssessmentService assessmentService) {
		this.assessmentService = assessmentService;
	}

	@PostMapping
	ResponseEntity<StartAssessmentResponse> startAssessment(
			@Valid @RequestBody StartAssessmentRequest request) {
		StartAssessmentResponse response = assessmentService.startAssessment(request);
		return ResponseEntity
				.created(URI.create("/api/v1/assessments/" + response.assessmentId()))
				.body(response);
	}

	@GetMapping("/{assessmentId}")
	AssessmentResponseView getAssessment(@PathVariable UUID assessmentId) {
		return assessmentService.getAssessment(assessmentId);
	}

	@PutMapping("/{assessmentId}/intake")
	RoutingOutcomeResponse saveIntake(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody IntakeRequest request,
			@RequestParam(required = false, defaultValue = "en") String language) {
		return assessmentService.saveIntake(assessmentId, request, language);
	}

	@GetMapping("/{assessmentId}/current-question")
	RoutingOutcomeResponse getCurrentQuestion(
			@PathVariable UUID assessmentId,
			@RequestParam(required = false, defaultValue = "en") String language) {
		return assessmentService.getCurrentQuestion(assessmentId, language);
	}

	@GetMapping("/{assessmentId}/adaptive-state")
	AdaptiveBeliefState getAdaptiveState(@PathVariable UUID assessmentId) {
		return assessmentService.getAdaptiveState(assessmentId);
	}

	@PostMapping("/{assessmentId}/answers")
	AnswerSubmissionResponse submitAnswer(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody AnswerSubmissionRequest request,
			@RequestParam(required = false, defaultValue = "en") String language) {
		return assessmentService.submitAnswer(assessmentId, request, language);
	}

	@PutMapping("/{assessmentId}/answers/{answerId}")
	AnswerSubmissionResponse correctAnswer(
			@PathVariable UUID assessmentId,
			@PathVariable UUID answerId,
			@Valid @RequestBody AnswerCorrectionRequest request) {
		return assessmentService.correctAnswer(assessmentId, answerId, request);
	}

	@PostMapping("/{assessmentId}/skip")
	AnswerSubmissionResponse skipQuestion(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody SkipQuestionRequest request) {
		return assessmentService.skipQuestion(assessmentId, request);
	}

	@PostMapping("/{assessmentId}/pause")
	AssessmentResponseView pause(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody VersionedActionRequest request) {
		return assessmentService.pause(assessmentId, request);
	}

	@PostMapping("/{assessmentId}/resume")
	RoutingOutcomeResponse resume(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody VersionedActionRequest request) {
		return assessmentService.resume(assessmentId, request);
	}

	@GetMapping("/{assessmentId}/progress")
	ProgressResponse getProgress(@PathVariable UUID assessmentId) {
		return assessmentService.getProgress(assessmentId);
	}

	@GetMapping("/{assessmentId}/snapshot")
	AssessmentSnapshotView getSnapshot(@PathVariable UUID assessmentId) {
		return assessmentService.getSnapshot(assessmentId);
	}

	@PostMapping("/{assessmentId}/submit")
	SubmissionResponse submitAssessment(
			@PathVariable UUID assessmentId,
			@Valid @RequestBody SubmitAssessmentRequest request) {
		return assessmentService.submitAssessment(assessmentId, request);
	}
}
