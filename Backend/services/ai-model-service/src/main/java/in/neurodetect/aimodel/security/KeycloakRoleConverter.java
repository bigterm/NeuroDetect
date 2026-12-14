package in.neurodetect.aimodel.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

public class KeycloakRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

	@Override
	public Collection<GrantedAuthority> convert(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (!(realmAccess instanceof Map<?, ?> map)) {
			return List.of();
		}
		Object rolesObj = map.get("roles");
		if (!(rolesObj instanceof Collection<?> roles)) {
			return List.of();
		}
		return roles.stream()
				.filter(Objects::nonNull)
				.map(Object::toString)
				.map(String::trim)
				.filter(r -> !r.isEmpty())
				.map(r -> r.startsWith("ROLE_") ? r : "ROLE_" + r.toUpperCase())
				.map(SimpleGrantedAuthority::new)
				.collect(Collectors.toUnmodifiableSet());
	}
}
