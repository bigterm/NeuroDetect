package in.neurodetect.review.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class IdentityAccessClient {

	private static final Logger log = LoggerFactory.getLogger(IdentityAccessClient.class);

	private final RestClient restClient;

	public IdentityAccessClient(
			@Value("${neurodetect.services.identity-url:http://127.0.0.1:8084}") String baseUrl) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(3))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(5));
		this.restClient = RestClient.builder()
				.baseUrl(baseUrl)
				.requestFactory(requestFactory)
				.build();
	}

	public record UserProfileView(
			String id,
			String subject,
			String email,
			String displayName,
			String accountType,
			String doctorVerificationStatus,
			boolean active) {}

	public record DoctorCaseItem(
			UUID caseId,
			UUID childId,
			String caseNumber,
			String childName,
			String reviewStatus,
			boolean consentActive) {}

	public record ChildView(
			UUID id,
			String displayName,
			String birthDate,
			String relationshipType) {}

	public UserProfileView getCurrentProfile(String bearerToken) {
		try {
			return restClient.get()
					.uri("/api/v1/me")
					.header("Authorization", "Bearer " + bearerToken)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(UserProfileView.class);
		} catch (Exception ex) {
			log.warn("Failed to fetch user profile: {}", ex.getMessage());
			return null;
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
			log.warn("Failed to fetch doctor assigned cases: {}", ex.getMessage());
			return Collections.emptyList();
		}
	}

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
			log.warn("Failed to fetch parent children: {}", ex.getMessage());
			return Collections.emptyList();
		}
	}
}
