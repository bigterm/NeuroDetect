package in.neurodetect.questionbank.question;

import java.util.Arrays;

import in.neurodetect.questionbank.exception.ApiException;
import org.springframework.http.HttpStatus;

enum SupportedLanguage {
	ENGLISH("en"),
	HINDI("hi"),
	HINGLISH("hi-Latn");

	private final String code;

	SupportedLanguage(String code) {
		this.code = code;
	}

	String code() {
		return code;
	}

	boolean isEnglish() {
		return this == ENGLISH;
	}

	static SupportedLanguage fromCode(String code) {
		return Arrays.stream(values())
				.filter(language -> language.code.equals(code))
				.findFirst()
				.orElseThrow(() -> new ApiException(
						"UNSUPPORTED_LANGUAGE",
						"Supported languages are en, hi, and hi-Latn.",
						HttpStatus.BAD_REQUEST));
	}
}
