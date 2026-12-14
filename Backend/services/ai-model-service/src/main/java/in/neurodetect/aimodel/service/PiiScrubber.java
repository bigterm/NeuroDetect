package in.neurodetect.aimodel.service;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Automated PII redaction pass enforced before any Doctor-verified case or uploaded
 * clinical note enters Admin fine-tuning datasets (DPDP Act / clinical privacy compliance).
 */
@Component
public class PiiScrubber {

	private static final Pattern EMAIL = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
	private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?:\\+?91[\\s-]?)?[6-9]\\d{9}(?!\\d)");
	private static final Pattern AADHAAR = Pattern.compile("(?<!\\d)\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}(?!\\d)");
	private static final Pattern LABELED_NAME = Pattern.compile("(?i)(?:child|patient|parent|mother|father|doctor|dr\\.)\\s*(?:name\\s*[:=-]\\s*|is\\s+)([A-Z][a-z]+(?:\\s+[A-Z][a-z]+){0,2})");

	public String scrub(String input) {
		if (input == null || input.isBlank()) {
			return "";
		}
		String out = EMAIL.matcher(input).replaceAll("[REDACTED_EMAIL]");
		out = PHONE.matcher(out).replaceAll("[REDACTED_PHONE]");
		out = AADHAAR.matcher(out).replaceAll("[REDACTED_ID]");
		out = LABELED_NAME.matcher(out).replaceAll("[REDACTED_PERSON]");
		return out.trim();
	}

	public boolean containsRawPii(String input) {
		if (input == null || input.isBlank()) {
			return false;
		}
		return EMAIL.matcher(input).find() || PHONE.matcher(input).find() || AADHAAR.matcher(input).find();
	}
}
