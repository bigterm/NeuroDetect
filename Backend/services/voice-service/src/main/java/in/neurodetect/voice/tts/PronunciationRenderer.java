package in.neurodetect.voice.tts;

import java.util.Locale;

import org.springframework.stereotype.Component;

/**
 * Pure-Java clinical pronunciation normalizer for English, Hindi (Devanagari), and Hinglish
 * (ports ConvoAI-Neuro PronunciationRenderer). Ensures natural, clear TTS pacing without
 * misreading slashes, ranges, or clinical acronyms.
 */
@Component
public class PronunciationRenderer {

	public String render(String rawText, String language) {
		if (rawText == null || rawText.isBlank()) {
			return "";
		}
		String text = rawText
				.replaceAll("\\s+", " ")
				.replace("**", "")
				.replace("__", "")
				.trim();

		String lang = normalizeLanguage(language);

		if ("hi".equals(lang)) {
			text = text
					.replace("ASD+ADHD", "ऑटिज़्म और ए डी एच डी")
					.replace("ASD", "ऑटिज़्म")
					.replace("ADHD", "ए डी एच डी")
					.replace("–", " से ")
					.replace("/", " या ");
			return ensureEndingPunctuation(text, "।");
		}

		if ("hi-Latn".equals(lang)) {
			text = text
					.replace("ASD+ADHD", "Autism aur A D H D")
					.replace("ASD", "Autism")
					.replace("ADHD", "A D H D")
					.replaceAll("(\\d+)\\s*[–-]\\s*(\\d+)", "$1 se $2")
					.replace("/", " ya ")
					.replaceAll("(?i)\\be\\.g\\.\\b", "jaise");
			return ensureEndingPunctuation(text, ".");
		}

		// English
		text = text
				.replace("ASD+ADHD", "Autism and A D H D")
				.replace("ASD", "Autism Spectrum")
				.replace("ADHD", "A D H D")
				.replaceAll("(\\d+)\\s*[–-]\\s*(\\d+)", "$1 to $2")
				.replaceAll("(?i)\\be\\.g\\.\\b", "for example")
				.replaceAll("(?i)\\bi\\.e\\.\\b", "that is")
				.replace("/", " or ");
		return ensureEndingPunctuation(text, ".");
	}

	public String normalizeLanguage(String language) {
		if (language == null || language.isBlank()) {
			return "en";
		}
		String trimmed = language.trim();
		if ("hi-latn".equalsIgnoreCase(trimmed) || "hinglish".equalsIgnoreCase(trimmed)) {
			return "hi-Latn";
		}
		String lower = trimmed.toLowerCase(Locale.ROOT);
		if ("hi".equals(lower) || "hindi".equals(lower)) {
			return "hi";
		}
		return "en";
	}

	private String ensureEndingPunctuation(String text, String fallbackPunctuation) {
		if (text.endsWith("?") || text.endsWith(".") || text.endsWith("!") || text.endsWith("।")) {
			return text;
		}
		return text + fallbackPunctuation;
	}
}
