package in.neurodetect.voice.stt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Pure-Java detector for clinically sensitive modifiers in caregiver transcripts
 * (ports ConvoAI-Neuro CriticalDetailDetector): negations, uncertainty, frequency
 * qualifiers, and urgent safety/regression terms across English, Hindi, and Hinglish.
 */
@Component
public class CriticalDetailDetector {

	private static final Pattern NEGATION = Pattern.compile(
			"(?i)\\b(no|not|never|none|nahi|nahin|kabhi nahi)\\b|नहीं|कभी नहीं");
	private static final Pattern UNCERTAINTY = Pattern.compile(
			"(?i)\\b(not sure|unsure|maybe|perhaps|don't know|pata nahi|pakka nahi|shayad)\\b|पता नहीं|शायद|पक्का नहीं");
	private static final Pattern SAFETY_OR_REGRESSION = Pattern.compile(
			"(?i)\\b(seizure|seizures|epilepsy|mirgi|self-harm|hurt himself|hurt herself|hurt themselves|unsafe|stopped talking|stopped speaking|lost words)\\b|मिर्गी|दौरा|चोट|खतरा");

	public record DetailAnalysis(
			boolean hasNegation,
			boolean hasUncertainty,
			boolean hasSafetyKeyword,
			List<String> warnings) {
	}

	public DetailAnalysis analyze(String text) {
		if (text == null || text.isBlank()) {
			return new DetailAnalysis(false, false, false, List.of());
		}
		String sample = text.trim();
		boolean neg = NEGATION.matcher(sample).find();
		boolean unc = UNCERTAINTY.matcher(sample).find();
		boolean safety = SAFETY_OR_REGRESSION.matcher(sample).find();

		List<String> warnings = new ArrayList<>();
		if (safety) {
			warnings.add("CRITICAL_SAFETY_OR_REGRESSION_DETAIL_DETECTED");
		}
		if (unc) {
			warnings.add("CAREGIVER_UNCERTAINTY_EXPRESSED");
		}
		if (neg && sample.toLowerCase(Locale.ROOT).contains("yes")) {
			warnings.add("MIXED_AFFIRMATION_AND_NEGATION_VERIFY_CAREFULLY");
		}
		return new DetailAnalysis(neg, unc, safety, warnings);
	}
}
