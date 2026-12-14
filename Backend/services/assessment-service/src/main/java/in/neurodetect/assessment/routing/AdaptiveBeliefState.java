package in.neurodetect.assessment.routing;

import java.util.List;

public record AdaptiveBeliefState(
		double asdProbability,
		double adhdProbability,
		double asdAdhdProbability,
		double healthyProbability,
		String leadingCategory,
		double confidence,
		double topTwoMargin,
		double entropy,
		int answeredCount,
		int uncertainCount,
		double uncertainRatio,
		int redFlagCount,
		List<String> redFlagQuestionIds,
		String activePathway,
		boolean categorySwitched,
		boolean sufficientToStop,
		String stoppingReason,
		List<String> topTriggerQuestionIds,
		double asdRating,
		double adhdRating,
		double asdAdhdRating,
		double normalRating,
		String aiPredictedCategory,
		String aiModelVersion,
		String aiRationale) {

	public AdaptiveBeliefState {
		redFlagQuestionIds = redFlagQuestionIds == null ? List.of() : List.copyOf(redFlagQuestionIds);
		topTriggerQuestionIds = topTriggerQuestionIds == null ? List.of() : List.copyOf(topTriggerQuestionIds);
	}

	public AdaptiveBeliefState(
			double asdProbability,
			double adhdProbability,
			double asdAdhdProbability,
			double healthyProbability,
			String leadingCategory,
			double confidence,
			double topTwoMargin,
			double entropy,
			int answeredCount,
			int uncertainCount,
			double uncertainRatio,
			int redFlagCount,
			List<String> redFlagQuestionIds,
			String activePathway,
			boolean categorySwitched,
			boolean sufficientToStop,
			String stoppingReason,
			List<String> topTriggerQuestionIds) {
		this(
				asdProbability,
				adhdProbability,
				asdAdhdProbability,
				healthyProbability,
				leadingCategory,
				confidence,
				topTwoMargin,
				entropy,
				answeredCount,
				uncertainCount,
				uncertainRatio,
				redFlagCount,
				redFlagQuestionIds,
				activePathway,
				categorySwitched,
				sufficientToStop,
				stoppingReason,
				topTriggerQuestionIds,
				Math.round(Math.max(0.0, Math.min(1.0, asdProbability)) * 100.0) / 10.0,
				Math.round(Math.max(0.0, Math.min(1.0, adhdProbability)) * 100.0) / 10.0,
				Math.round(Math.max(0.0, Math.min(1.0, asdAdhdProbability)) * 100.0) / 10.0,
				Math.round(Math.max(0.0, Math.min(1.0, healthyProbability)) * 100.0) / 10.0,
				"HEALTHY".equalsIgnoreCase(leadingCategory) ? "NORMAL" : leadingCategory,
				null,
				null);
	}
}
