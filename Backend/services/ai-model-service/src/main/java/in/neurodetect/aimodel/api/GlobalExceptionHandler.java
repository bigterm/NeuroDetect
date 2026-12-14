package in.neurodetect.aimodel.api;

import java.time.Instant;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex, HttpServletRequest request) {
		return ResponseEntity.status(ex.getStatusCode()).body(Map.of(
				"code", "AI_MODEL_REQUEST_ERROR",
				"message", ex.getReason() != null ? ex.getReason() : "Request could not be completed.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}
}
