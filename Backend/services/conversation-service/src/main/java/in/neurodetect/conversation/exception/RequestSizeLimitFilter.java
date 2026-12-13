package in.neurodetect.conversation.exception;

import java.io.IOException;
import java.time.Instant;

import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(1)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

	private static final long MAX_JSON_REQUEST_BYTES = 64 * 1024;
	private static final long MULTIPART_OVERHEAD_BYTES = 512 * 1024;
	private final ObjectMapper objectMapper;
	private final long maxAudioBytes;

	public RequestSizeLimitFilter(
			ObjectMapper objectMapper,
			@Value("${stt.max-upload-bytes:10485760}") long maxAudioBytes) {
		this.objectMapper = objectMapper;
		this.maxAudioBytes = maxAudioBytes;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		boolean transcriptionRequest = request.getRequestURI().matches(
				"/api/v1/conversations/[0-9a-fA-F-]{36}/transcriptions");
		long requestLimit = transcriptionRequest
				? maxAudioBytes + MULTIPART_OVERHEAD_BYTES
				: MAX_JSON_REQUEST_BYTES;
		if (request.getContentLengthLong() > requestLimit) {
			Object correlation = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
			response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
			response.setContentType("application/json");
			objectMapper.writeValue(response.getOutputStream(), new ApiError(
					transcriptionRequest ? "AUDIO_TOO_LARGE" : "INVALID_INPUT",
					transcriptionRequest
							? "The recording exceeds the configured upload limit."
							: "The request body is too large.",
					request.getRequestURI(),
					correlation == null ? null : correlation.toString(),
					Instant.now()));
			return;
		}
		filterChain.doFilter(request, response);
	}
}
