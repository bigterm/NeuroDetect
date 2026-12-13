package in.neurodetect.messaging.exception;

import java.time.Instant;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(ApiException.class)
	ResponseEntity<Map<String, Object>> handleApi(ApiException ex, HttpServletRequest request) {
		return ResponseEntity.status(ex.getStatus()).body(Map.of(
				"code", ex.getCode(),
				"message", ex.getMessage(),
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
				"code", "MESSAGE_VALIDATION_FAILED",
				"message", "Message or thread payload validation failed.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ResponseEntity<Map<String, Object>> handleConcurrency(OptimisticLockingFailureException ex, HttpServletRequest request) {
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
				"code", "CONCURRENT_UPDATE",
				"message", "The thread was updated concurrently. Please retry.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<Map<String, Object>> handleDenied(AccessDeniedException ex, HttpServletRequest request) {
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
				"code", "PARTICIPANT_NOT_AUTHORIZED",
				"message", "You are not authorized to access this conversation.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}
}
