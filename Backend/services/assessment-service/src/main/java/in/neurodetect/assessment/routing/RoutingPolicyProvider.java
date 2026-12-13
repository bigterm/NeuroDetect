package in.neurodetect.assessment.routing;

public interface RoutingPolicyProvider {

	RoutingPolicy currentPolicy();

	default RoutingPolicy currentPolicy(String questionnaireCode) {
		return currentPolicy();
	}

	RoutingPolicy getPolicy(String policyId, int version);
}
