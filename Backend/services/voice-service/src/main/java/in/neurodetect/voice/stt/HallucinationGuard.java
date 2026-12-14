package in.neurodetect.voice.stt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Pure-Java Whisper hallucination guard (ports ConvoAI-Neuro hallucination_guard.py).
 * Detects known YouTube/subtitle phantom artifacts, silence hallucinations, and runaway
 * repetition loops before transcripts reach caregiver confirmation or clinical parsing.
 */
@Component
public class HallucinationGuard {

	private static final Set<String> KNOWN_PHANTOM_PHRASES = Set.of(
			"thank you for watching",
			"thanks for watching",
			"please subscribe",
			"like and subscribe",
			"subtitles by",
			"amara.org",
			"transcribed by",
			"captioning provided by",
			"you",
			"bye.",
			"thank you.",
			"mbc 뉴스",
			"sottotitoli",
			"untertitel");

	private static final Pattern BRACKETED_NOISE = Pattern.compile(
			"^\\s*(\\[(?:music|applause|laughter|silence|blank_audio|inaudible)\\]|\\((?:music|silence|sighs)\\)|♪+)+\\s*$",
			Pattern.CASE_INSENSITIVE);

	public record GuardVerdict(
			String cleanedText,
			boolean rejectedAsHallucination,
			List<String> warnings) {
	}

	public GuardVerdict evaluate(String rawText) {
		if (rawText == null || rawText.isBlank()) {
			return new GuardVerdict("", true, List.of("EMPTY_TRANSCRIPT"));
		}

		String cleaned = rawText.replaceAll("\\s+", " ").trim();
		String lower = cleaned.toLowerCase(Locale.ROOT);
		List<String> warnings = new ArrayList<>();

		if (BRACKETED_NOISE.matcher(cleaned).matches()) {
			return new GuardVerdict("", true, List.of("HALLUCINATION_NON_SPEECH_TOKEN"));
		}

		for (String phantom : KNOWN_PHANTOM_PHRASES) {
			if (lower.equals(phantom) || (lower.length() <= phantom.length() + 4 && lower.contains(phantom))) {
				return new GuardVerdict("", true, List.of("HALLUCINATION_PHANTOM_PHRASE"));
			}
		}

		// Detect runaway repetition loops (e.g., same token repeated 5+ times consecutively)
		String[] tokens = lower.split("\\s+");
		if (tokens.length >= 5) {
			int consecutive = 1;
			for (int i = 1; i < tokens.length; i++) {
				if (tokens[i].equals(tokens[i - 1])) {
					consecutive++;
					if (consecutive >= 5) {
						warnings.add("HALLUCINATION_REPETITION_LOOP");
						return new GuardVerdict("", true, warnings);
					}
				} else {
					consecutive = 1;
				}
			}
		}

		// Strip inline bracketed non-speech tags like [music] while keeping real caregiver speech
		String stripped = cleaned.replaceAll("(?i)\\[(?:music|applause|laughter|silence|blank_audio)\\]", "").replaceAll("\\s+", " ").trim();
		if (stripped.isBlank()) {
			return new GuardVerdict("", true, List.of("HALLUCINATION_NON_SPEECH_TOKEN"));
		}
		if (!stripped.equals(cleaned)) {
			warnings.add("NON_SPEECH_TAGS_REMOVED");
		}

		return new GuardVerdict(stripped, false, warnings);
	}
}
