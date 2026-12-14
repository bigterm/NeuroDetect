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
		List<String> topTriggerQuestionIds) {

	public AdaptiveBeliefState {
		redFlagQuestionIds = redFlagQuestionIds == null ? List.of() : List.copyOf(redFlagQuestionIds);
		topTriggerQuestionIds = topTriggerQuestionIds == null ? List.of() : List.copyOf(topTriggerQuestionIds);
	}
}
