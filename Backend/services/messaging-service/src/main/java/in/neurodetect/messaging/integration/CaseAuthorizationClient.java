package in.neurodetect.messaging.integration;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import in.neurodetect.messaging.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class CaseAuthorizationClient {

	private static final Logger log = LoggerFactory.getLogger(CaseAuthorizationClient.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient caseClient;
	private final RestClient identityClient;
	private final String caseServiceKey;

	public record AuthorizedCaseContext(
			UUID caseId,
			String caseReference,
			UUID childId,
			String caregiverUserId,
			String assignedDoctorName,
			String caseStatus
	) {}

	public record CaseDetailDto(
			UUID id,
			String caseReference,
			UUID assessmentId,
			UUID childReference,
			String caregiverReference,
			String status,
			String childDisplayName,
			String assignedDoctorName
	) {}

	public record DoctorCaseItemDto(
			UUID caseId,
			UUID childId,
			String caseNumber,
			String childName,
			String reviewStatus,
			boolean consentActive
	) {}

	public CaseAuthorizationClient(
			@Value("${neurodetect.services.case-management-url:http://127.0.0.1:8085}") String caseUrl,
			@Value("${neurodetect.services.identity-url:http://127.0.0.1:8084}") String identityUrl,
			@Value("${neurodetect.internal.case-api-key:case-service-internal-secret-2026}") String caseServiceKey) {
		this.caseServiceKey = caseServiceKey;
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
		JdkClientHttpRequestFactory rf = new JdkClientHttpRequestFactory(http);
		rf.setReadTimeout(Duration.ofSeconds(4));
		this.caseClient = RestClient.builder().baseUrl(caseUrl).requestFactory(rf).build();
		this.identityClient = RestClient.builder().baseUrl(identityUrl).requestFactory(rf).build();
	}

	/**
	 * Fail-closed verification that the caller (DOCTOR or PARENT) is authorized for the given case.
	 */
	public AuthorizedCaseContext verifyCaseAccess(UUID caseId, String userId, String role, String bearerToken) {
		CaseDetailDto detail;
		try {
			detail = caseClient.get()
					.uri("/api/v1/cases/internal/{id}", caseId)
					.header(SERVICE_KEY_HEADER, caseServiceKey)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(CaseDetailDto.class);
		} catch (Exception ex) {
			log.warn("Case lookup failed for case {}: {}", caseId, ex.getMessage());
			throw new ApiException(
					"ASSIGNMENT_REQUIRED",
					"Unable to verify case authorization at this time.",
					HttpStatus.FORBIDDEN);
		}

		if (detail == null) {
			throw new ApiException("THREAD_NOT_FOUND", "Referenced case was not found.", HttpStatus.NOT_FOUND);
		}

		if ("PARENT".equalsIgnoreCase(role)) {
			if (detail.caregiverReference() == null || !detail.caregiverReference().equals(userId)) {
				throw new ApiException(
						"PARTICIPANT_NOT_AUTHORIZED",
						"You are not authorized for this child's case.",
						HttpStatus.FORBIDDEN);
			}
			return new AuthorizedCaseContext(
					detail.id(), detail.caseReference(), detail.childReference(),
					detail.caregiverReference(), detail.assignedDoctorName(), detail.status());
		}

		if ("DOCTOR".equalsIgnoreCase(role)) {
			try {
				List<DoctorCaseItemDto> assigned = identityClient.get()
						.uri("/api/v1/doctor/cases")
						.header("Authorization", "Bearer " + bearerToken)
						.accept(MediaType.APPLICATION_JSON)
						.retrieve()
						.body(new ParameterizedTypeReference<List<DoctorCaseItemDto>>() {});
				boolean authorized = assigned != null && assigned.stream()
						.anyMatch(item ->
								(item.caseId() != null && item.caseId().equals(caseId))
								|| (detail.childReference() != null && detail.childReference().equals(item.childId())));
				if (!authorized) {
					throw new ApiException(
							"PARTICIPANT_NOT_AUTHORIZED",
							"You are not assigned to this case.",
							HttpStatus.FORBIDDEN);
				}
			} catch (ApiException ex) {
				throw ex;
			} catch (Exception ex) {
				log.warn("Doctor assignment verification failed for user {} on case {}: {}", userId, caseId, ex.getMessage());
				throw new ApiException(
						"ASSIGNMENT_REQUIRED",
						"Doctor assignment verification failed.",
						HttpStatus.FORBIDDEN);
			}
			return new AuthorizedCaseContext(
					detail.id(), detail.caseReference(), detail.childReference(),
					detail.caregiverReference(), detail.assignedDoctorName(), detail.status());
		}

		throw new ApiException(
				"PARTICIPANT_NOT_AUTHORIZED",
				"Only assigned doctors and authorized caregivers may participate in clinical messaging.",
				HttpStatus.FORBIDDEN);
	}
}
