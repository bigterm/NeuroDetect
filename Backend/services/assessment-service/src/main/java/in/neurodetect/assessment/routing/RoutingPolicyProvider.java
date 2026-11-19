package in.neurodetect.assessment.routing;

public interface RoutingPolicyProvider {

	RoutingPolicy currentPolicy();

	RoutingPolicy getPolicy(String policyId, int version);
}
