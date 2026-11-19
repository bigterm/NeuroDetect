package in.neurodetect.assessment.routing;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("production | (!local & !test & !integration)")
public class UnavailableRoutingPolicyProvider implements RoutingPolicyProvider {

	private static final String MESSAGE =
			"No approved routing-policy provider is available; synthetic policies are disabled outside local/test profiles";

	@Override
	public RoutingPolicy currentPolicy() {
		throw new RoutingPolicyUnavailableException(MESSAGE);
	}

	@Override
	public RoutingPolicy getPolicy(String policyId, int version) {
		throw new RoutingPolicyUnavailableException(MESSAGE);
	}
}
