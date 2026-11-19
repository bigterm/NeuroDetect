package in.neurodetect.assessment.assessment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import in.neurodetect.assessment.questionbank.QuestionBankGateway;
import in.neurodetect.assessment.questionbank.RestQuestionBankGateway;
import in.neurodetect.assessment.questionbank.SyntheticQuestionBankGateway;
import in.neurodetect.assessment.routing.PolicyStatus;
import in.neurodetect.assessment.routing.RoutingPolicyProvider;
import in.neurodetect.assessment.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles(profiles = "integration", inheritProfiles = false)
class IntegrationProfileWiringTests extends PostgreSqlIntegrationTest {

	@Autowired
	private ApplicationContext applicationContext;

	@Autowired
	private QuestionBankGateway questionBankGateway;

	@Autowired
	private RoutingPolicyProvider routingPolicyProvider;

	@Autowired
	private AssessmentService assessmentService;

	@Test
	void usesRealHttpGatewaySyntheticPolicyAndDevelopmentControllersTogether() {
		assertThat(questionBankGateway).isInstanceOf(RestQuestionBankGateway.class);
		assertThat(applicationContext.getBeansOfType(SyntheticQuestionBankGateway.class)).isEmpty();
		assertThat(routingPolicyProvider.currentPolicy().status()).isEqualTo(PolicyStatus.SYNTHETIC_TEST_ONLY);
		assertThatCode(() -> assessmentService.verifyPolicyMayRun(routingPolicyProvider.currentPolicy()))
				.doesNotThrowAnyException();
		assertThat(applicationContext.getBeansOfType(AssessmentController.class)).hasSize(1);
		assertThat(applicationContext.getBeansOfType(DevelopmentAssessmentController.class)).hasSize(1);
	}
}
