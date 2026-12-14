package in.neurodetect.assessment.routing;

import java.util.Map;

public record AdaptiveMetadata(
		String category,
		String rawDomain,
		boolean differential,
		boolean redFlag,
		boolean medicalRuleOut,
		String settingContext,
		double informationWeight,
		Map<String, String> optionSignals) {

	public AdaptiveMetadata {
		optionSignals = optionSignals == null ? Map.of() : Map.copyOf(optionSignals);
	}

	public String signalForOption(String optionCode) {
		if (optionCode == null) {
			return "CONTEXT_MEDICAL";
		}
		return optionSignals.getOrDefault(optionCode.trim().toUpperCase(java.util.Locale.ROOT), "CONTEXT_MEDICAL");
	}
}
