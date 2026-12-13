package in.neurodetect.identity.security;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
public class KeycloakAdminClient {

	private static final Logger log = LoggerFactory.getLogger(KeycloakAdminClient.class);

	private final String serverUrl;
	private final String realm;
	private final String clientId;
	private final String clientSecret;
	private final boolean syncEnabled;
	private final RestClient restClient;

	public KeycloakAdminClient(
			@Value("${neurodetect.keycloak.server-url:http://127.0.0.1:8080}") String serverUrl,
			@Value("${neurodetect.keycloak.realm:neurodetect}") String realm,
			@Value("${neurodetect.keycloak.admin-client-id:identity-admin-client}") String clientId,
			@Value("${neurodetect.keycloak.admin-client-secret:identity-admin-secret-dev-99}") String clientSecret,
			@Value("${neurodetect.keycloak.admin-sync-enabled:false}") boolean syncEnabled) {
		this.serverUrl = serverUrl.replaceAll("/$", "");
		this.realm = realm;
		this.clientId = clientId;
		this.clientSecret = clientSecret;
		this.syncEnabled = syncEnabled;
		this.restClient = RestClient.builder().baseUrl(this.serverUrl).build();
	}

	public boolean isSyncEnabled() {
		return syncEnabled;
	}

	/**
	 * Synchronises realm role assignments in Keycloak for a given subject.
	 * Runs best-effort: failure logs a warning without breaking database consistency.
	 */
	public boolean syncUserRole(String keycloakSubject, String roleName, boolean assign) {
		if (!syncEnabled) {
			log.info("Keycloak role synchronisation skipped for subject={} role={} (sync disabled/dev-mode)",
					keycloakSubject, roleName);
			return false;
		}

		if (keycloakSubject == null || keycloakSubject.isBlank()) {
			log.warn("Cannot synchronise Keycloak role: missing subject identifier");
			return false;
		}

		try {
			String adminToken = fetchAdminAccessToken();
			if (adminToken == null || adminToken.isBlank()) {
				log.warn("Unable to obtain Keycloak admin access token for role sync");
				return false;
			}

			// 1. Get role representation
			@SuppressWarnings("unchecked")
			Map<String, Object> roleRepresentation = restClient.get()
					.uri("/admin/realms/{realm}/roles/{roleName}", realm, roleName)
					.header("Authorization", "Bearer " + adminToken)
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(Map.class);

			if (roleRepresentation == null || !roleRepresentation.containsKey("id")) {
				log.warn("Role {} not found in Keycloak realm {}", roleName, realm);
				return false;
			}

			// 2. Assign or remove role mapping
			if (assign) {
				restClient.post()
						.uri("/admin/realms/{realm}/users/{userId}/role-mappings/realm", realm, keycloakSubject)
						.header("Authorization", "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.body(List.of(roleRepresentation))
						.retrieve()
						.toBodilessEntity();
				log.info("Successfully assigned Keycloak role {} to subject {}", roleName, keycloakSubject);
			} else {
				restClient.method(org.springframework.http.HttpMethod.DELETE)
						.uri("/admin/realms/{realm}/users/{userId}/role-mappings/realm", realm, keycloakSubject)
						.header("Authorization", "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.body(List.of(roleRepresentation))
						.retrieve()
						.toBodilessEntity();
				log.info("Successfully removed Keycloak role {} from subject {}", roleName, keycloakSubject);
			}
			return true;
		} catch (Exception ex) {
			log.error("Failed to synchronise Keycloak role {} for subject {}: {}", roleName, keycloakSubject, ex.getMessage());
			return false;
		}
	}

	private String fetchAdminAccessToken() {
		try {
			MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
			form.add("grant_type", "client_credentials");
			form.add("client_id", clientId);
			form.add("client_secret", clientSecret);

			@SuppressWarnings("unchecked")
			Map<String, Object> response = restClient.post()
					.uri("/realms/{realm}/protocol/openid-connect/token", realm)
					.contentType(MediaType.APPLICATION_FORM_URLENCODED)
					.body(form)
					.retrieve()
					.body(Map.class);

			if (response != null && response.containsKey("access_token")) {
				return (String) response.get("access_token");
			}
		} catch (Exception ex) {
			log.warn("Error acquiring Keycloak admin token: {}", ex.getMessage());
		}
		return null;
	}
}
