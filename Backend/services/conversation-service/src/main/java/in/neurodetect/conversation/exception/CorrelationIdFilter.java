package in.neurodetect.conversation.exception;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(0)
public class CorrelationIdFilter extends OncePerRequestFilter {

	public static final String HEADER_NAME = "X-Correlation-ID";
	public static final String ATTRIBUTE_NAME = CorrelationIdFilter.class.getName() + ".correlationId";
	private static final Pattern SAFE_VALUE = Pattern.compile("[A-Za-z0-9._-]{1,128}");

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String supplied = request.getHeader(HEADER_NAME);
		String correlationId = supplied != null && SAFE_VALUE.matcher(supplied).matches()
				? supplied
				: UUID.randomUUID().toString();
		request.setAttribute(ATTRIBUTE_NAME, correlationId);
		response.setHeader(HEADER_NAME, correlationId);
		MDC.put("correlationId", correlationId);
		try {
			filterChain.doFilter(request, response);
		}
		finally {
			MDC.remove("correlationId");
		}
	}
}
