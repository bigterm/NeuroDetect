package in.neurodetect.assessment.questionbank;

import java.util.List;

import in.neurodetect.assessment.routing.QuestionReference;

public record QuestionContent(
		QuestionReference reference,
		String language,
		String text,
		String responseFormat,
		List<String> options,
		String contentStatus) {
}
