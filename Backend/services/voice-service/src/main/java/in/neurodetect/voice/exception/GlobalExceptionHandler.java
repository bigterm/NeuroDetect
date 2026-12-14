package in.neurodetect.voice.exception;

import java.time.Instant;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(VoiceException.class)
	public ResponseEntity<Map<String, Object>> handleVoice(VoiceException ex, HttpServletRequest request) {
		return ResponseEntity.status(ex.getStatus()).body(Map.of(
				"code", ex.getCode(),
				"message", ex.getMessage(),
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<Map<String, Object>> handleTooLarge(MaxUploadSizeExceededException ex, HttpServletRequest request) {
		return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of(
				"code", "AUDIO_TOO_LARGE",
				"message", "Uploaded audio exceeds the maximum allowed size.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
		return ResponseEntity.badRequest().body(Map.of(
				"code", "INVALID_REQUEST",
				"message", "Request validation failed.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex, HttpServletRequest request) {
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
				"code", "VOICE_SERVICE_ERROR",
				"message", "Voice processing failed unexpectedly.",
				"path", request.getRequestURI(),
				"timestamp", Instant.now().toString()));
	}
}
