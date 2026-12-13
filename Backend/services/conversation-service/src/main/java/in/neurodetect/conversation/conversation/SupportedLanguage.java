package in.neurodetect.conversation.conversation;

import java.util.Arrays;

public enum SupportedLanguage {
	ENGLISH("en"),
	HINDI("hi"),
	HINGLISH("hi-Latn");

	private final String code;

	SupportedLanguage(String code) {
		this.code = code;
	}

	public String code() {
		return code;
	}

	public static SupportedLanguage fromCode(String code) {
		return Arrays.stream(values())
				.filter(language -> language.code.equals(code))
				.findFirst()
				.orElse(null);
	}
}
