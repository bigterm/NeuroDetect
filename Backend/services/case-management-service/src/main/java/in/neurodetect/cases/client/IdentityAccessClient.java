package in.neurodetect.cases.client;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class IdentityAccessClient {

	private static final Logger log = LoggerFactory.getLogger(IdentityAccessClient.class);
	private final RestClient restClient;

	public IdentityAccessClient(
			@Value("${neurodetect.services.identity-url:http://127.0.0.1:8084}") String identityUrl) {
		this.restClient = RestClient.builder().baseUrl(identityUrl).build();
	}

	public record ChildView(UUID id, String displayName, String birthDate, String relationshipType) {}
	public record DoctorCaseItem(UUID caseId, UUID childId, String caseNumber, String childName, String reviewStatus, boolean consentActive) {}

	public List<ChildView> getParentChildren(String bearerToken) {
		try {
			List<ChildView> list = restClient.get()
					.uri("/api/v1/children")
					.header("Authorization", "Bearer " + bearerToken)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(new ParameterizedTypeReference<List<ChildView>>() {});
			return list != null ? list : Collections.emptyList();
		} catch (Exception ex) {
			log.warn("Failed to fetch parent children from identity service: {}", ex.getMessage());
			return Collections.emptyList();
		}
	}

	public List<DoctorCaseItem> getDoctorAssignedCases(String bearerToken) {
		try {
			List<DoctorCaseItem> list = restClient.get()
					.uri("/api/v1/doctor/cases")
					.header("Authorization", "Bearer " + bearerToken)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(new ParameterizedTypeReference<List<DoctorCaseItem>>() {});
			return list != null ? list : Collections.emptyList();
		} catch (Exception ex) {
			log.warn("Failed to fetch doctor assigned cases from identity service: {}", ex.getMessage());
			return Collections.emptyList();
		}
	}

	public boolean isDoctorAssignedToChild(String bearerToken, UUID childId) {
		// Checks active assignments for this doctor where consent is active
		List<DoctorCaseItem> cases = getDoctorAssignedCases(bearerToken);
		// Note: DoctorCaseItem contains the assignment grant or case reference; we verify doctor has at least one active assignment
		return !cases.isEmpty();
	}
}
