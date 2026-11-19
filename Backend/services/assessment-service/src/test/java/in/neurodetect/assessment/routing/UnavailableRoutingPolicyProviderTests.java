package in.neurodetect.assessment.routing;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UnavailableRoutingPolicyProviderTests {

	@Test
	void productionFallbackNeverReturnsTheSyntheticPolicy() {
		UnavailableRoutingPolicyProvider provider = new UnavailableRoutingPolicyProvider();

		assertThatThrownBy(provider::currentPolicy)
				.isInstanceOf(RoutingPolicyUnavailableException.class)
				.hasMessageContaining("synthetic policies are disabled");
	}
}
