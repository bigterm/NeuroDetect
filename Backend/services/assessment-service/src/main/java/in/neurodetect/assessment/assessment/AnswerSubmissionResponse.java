package in.neurodetect.assessment.assessment;

import java.util.UUID;

public record AnswerSubmissionResponse(
		UUID answerId,
		int revisionNumber,
		RoutingOutcomeResponse routingOutcome) {
}
