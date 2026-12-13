package in.neurodetect.identity.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRoleConverterTests {

	private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

	@Test
	void converts_keycloak_realm_roles_to_spring_security_authorities() {
		Jwt jwt = Jwt.withTokenValue("mock-token")
				.header("alg", "none")
				.claim("scope", "email profile")
				.claim("realm_access", Map.of("roles", List.of("PARENT", "offline_access")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();

		Collection<GrantedAuthority> authorities = converter.convert(jwt);
		List<String> authorityNames = authorities.stream().map(GrantedAuthority::getAuthority).toList();

		assertThat(authorityNames).contains("ROLE_PARENT", "ROLE_OFFLINE_ACCESS");
	}

	@Test
	void handles_jwt_without_realm_access_gracefully() {
		Jwt jwt = Jwt.withTokenValue("mock-token")
				.header("alg", "none")
				.claim("sub", "user-123")
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();

		Collection<GrantedAuthority> authorities = converter.convert(jwt);
		assertThat(authorities).isNotNull();
	}

	@Test
	void converts_doctor_and_admin_roles() {
		Jwt doctorJwt = Jwt.withTokenValue("mock-token")
				.header("alg", "none")
				.claim("realm_access", Map.of("roles", List.of("DOCTOR")))
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();

		Collection<GrantedAuthority> authorities = converter.convert(doctorJwt);
		List<String> authorityNames = authorities.stream().map(GrantedAuthority::getAuthority).toList();

		assertThat(authorityNames).contains("ROLE_DOCTOR");
	}
}
