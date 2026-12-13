package in.neurodetect.assessment.assessment;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StartAssessmentRequest(
		UUID participantReference,
		@Size(max = 64)
		@Pattern(regexp = "CASST_(ASD|ADHD|COMBINED)_PARENT")
		String questionnaireCode,
		@Min(1)
		Integer questionnaireVersion) {

	public StartAssessmentRequest(UUID participantReference) {
		this(participantReference, null, null);
	}

	public StartAssessmentRequest(UUID participantReference, String questionnaireCode) {
		this(participantReference, questionnaireCode, null);
	}
}
