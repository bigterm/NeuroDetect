package in.neurodetect.assessment.assessment;

import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("(local | test | integration) & !production")
@RequestMapping("/api/v1/dev/assessments")
public class DevelopmentAssessmentController {

	private final AssessmentService assessmentService;

	public DevelopmentAssessmentController(AssessmentService assessmentService) {
		this.assessmentService = assessmentService;
	}

	@GetMapping("/{assessmentId}/routing-history")
	List<RoutingDecisionResponse> getRoutingHistory(@PathVariable UUID assessmentId) {
		return assessmentService.getRoutingHistory(assessmentId);
	}

	@GetMapping("/{assessmentId}/question-audit")
	List<QuestionAuditResponse> getQuestionAudit(@PathVariable UUID assessmentId) {
		return assessmentService.getQuestionAudit(assessmentId);
	}
}
