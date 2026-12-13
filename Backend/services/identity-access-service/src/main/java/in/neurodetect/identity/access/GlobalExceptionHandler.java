package in.neurodetect.identity.access;

import java.time.Instant;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ConsentRequiredException.class)
	public ResponseEntity<Map<String, Object>> handleConsentRequired(ConsentRequiredException ex) {
		log.warn("Consent required: {}", ex.getMessage());
		return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED).body(Map.of(
				"code", "CONSENT_REQUIRED",
				"message", ex.getMessage() != null ? ex.getMessage() : "Active caregiver consent is required.",
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
		log.warn("Invalid assignment request or argument: {}", ex.getMessage());
		String msg = ex.getMessage() != null ? ex.getMessage() : "Invalid request argument.";
		boolean isConflict = msg.toLowerCase().contains("already exists") || msg.toLowerCase().contains("already assigned");
		HttpStatus status = isConflict ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
		String code = isConflict ? "ASSIGNMENT_CONFLICT" : "INVALID_REQUEST";
		return ResponseEntity.status(status).body(Map.of(
				"code", code,
				"message", msg,
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
	public ResponseEntity<Map<String, Object>> handleDataIntegrity(org.springframework.dao.DataIntegrityViolationException ex) {
		log.warn("Database constraint or unique key violation: {}", ex.getMessage());
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
				"code", "ASSIGNMENT_CONFLICT",
				"message", "An active clinical assignment grant already exists for this patient and clinician.",
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(IllegalStateException.class)
	public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException ex) {
		log.warn("Illegal state: {}", ex.getMessage());
		return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
				"code", "ILLEGAL_STATE",
				"message", ex.getMessage() != null ? ex.getMessage() : "Operation conflict.",
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
		log.warn("Access denied: {}", ex.getMessage());
		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
				"code", "ACCESS_DENIED",
				"message", ex.getMessage() != null ? ex.getMessage() : "Access is denied.",
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
		String msg = ex.getBindingResult().getFieldErrors().stream()
				.map(fe -> fe.getField() + " " + fe.getDefaultMessage())
				.findFirst()
				.orElse("Validation failed");
		log.warn("Validation error: {}", msg);
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
				"code", "VALIDATION_FAILED",
				"message", msg,
				"timestamp", Instant.now().toString()
		));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
		log.error("Unhandled error in identity-access-service: ", ex);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
				"code", "INTERNAL_ERROR",
				"message", "An unexpected error occurred while processing the request.",
				"timestamp", Instant.now().toString()
		));
	}
}
