package in.neurodetect.assessment.questionbank;

import java.util.List;

import in.neurodetect.assessment.routing.QuestionReference;

public record QuestionContent(
		QuestionReference reference,
		String language,
		String text,
		String responseFormat,
		List<QuestionOption> options,
		String contentStatus,
		String voiceReadableText,
		String exampleText) {

	public QuestionContent {
		options = options == null ? List.of() : List.copyOf(options);
	}

	public QuestionContent(
			QuestionReference reference,
			String language,
			String text,
			String responseFormat,
			List<QuestionOption> options,
			String contentStatus) {
		this(reference, language, text, responseFormat, options, contentStatus, text, null);
	}
}
