package in.neurodetect.questionbank.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ServiceKeyAuthenticationFilter extends OncePerRequestFilter {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final byte[] expectedKey;

	public ServiceKeyAuthenticationFilter(@Value("${question-bank.service-key:question-bank-internal-secret-2026}") String serviceKey) {
		this.expectedKey = (serviceKey == null ? "" : serviceKey).getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String header = request.getHeader(SERVICE_KEY_HEADER);
		if (header != null && expectedKey.length > 0) {
			byte[] supplied = header.getBytes(StandardCharsets.UTF_8);
			if (MessageDigest.isEqual(expectedKey, supplied)) {
				UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
						"internal-service",
						null,
						List.of(
								new SimpleGrantedAuthority("ROLE_ADMIN"),
								new SimpleGrantedAuthority("ROLE_QUESTION_EDITOR"),
								new SimpleGrantedAuthority("ROLE_PARENT"),
								new SimpleGrantedAuthority("ROLE_DOCTOR")));
				SecurityContextHolder.getContext().setAuthentication(auth);
			}
		}
		filterChain.doFilter(request, response);
	}
}
