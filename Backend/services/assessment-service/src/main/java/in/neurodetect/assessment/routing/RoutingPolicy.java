package in.neurodetect.assessment.routing;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public record RoutingPolicy(
		String policyId,
		int version,
		PolicyStatus status,
		List<PolicyQuestion> questions,
		String syntheticEscalationQuestionId) {

	public RoutingPolicy {
		questions = questions.stream()
				.sorted(Comparator.comparingInt(PolicyQuestion::priority)
						.thenComparing(question -> question.reference().questionId()))
				.toList();
		Set<String> ids = questions.stream()
				.map(question -> question.reference().questionId())
				.collect(Collectors.toSet());
		if (ids.size() != questions.size()) {
			throw new IllegalArgumentException("Routing policy contains duplicate question IDs");
		}
	}

	public PolicyQuestion question(String questionId) {
		return questions.stream()
				.filter(question -> question.reference().questionId().equals(questionId))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Question is not part of the pinned routing policy"));
	}

	public Map<String, PolicyQuestion> questionsById() {
		return questions.stream().collect(Collectors.toUnmodifiableMap(
				question -> question.reference().questionId(),
				Function.identity()));
	}

	public boolean hasAdaptiveMetadata() {
		return questions.stream().anyMatch(question -> question.adaptiveMetadata() != null);
	}
}
