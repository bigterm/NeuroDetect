package in.neurodetect.cases.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	@ConditionalOnProperty(name = "neurodetect.security.enabled", havingValue = "true", matchIfMissing = true)
	SecurityFilterChain secured(HttpSecurity http) throws Exception {
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
		return http
				.csrf(csrf -> csrf.disable())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(requests -> requests
						.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/api/v1/cases/internal/**").permitAll() // Authenticated via internal API key header
						.requestMatchers("/api/v1/cases/my/**").hasRole("PARENT")
						.requestMatchers("/api/v1/cases/assigned/**").hasRole("DOCTOR")
						.requestMatchers("/api/v1/cases/*/status").hasRole("ADMIN")
						.requestMatchers("/api/v1/cases").hasRole("ADMIN")
						.anyRequest().hasAnyRole("PARENT", "DOCTOR", "ADMIN"))
				.oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
				.build();
	}

	@Bean
	@ConditionalOnProperty(name = "neurodetect.security.enabled", havingValue = "false")
	SecurityFilterChain syntheticOnly(HttpSecurity http) throws Exception {
		return http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
	}
}
