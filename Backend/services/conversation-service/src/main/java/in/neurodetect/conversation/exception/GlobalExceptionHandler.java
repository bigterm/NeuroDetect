package in.neurodetect.conversation.exception;

import java.time.Instant;

import in.neurodetect.conversation.assessmentclient.AssessmentClientException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiError> handleApi(ApiException exception, HttpServletRequest request) {
		return response(exception.getStatus(), exception.getCode(), exception.getMessage(), request);
	}

	@ExceptionHandler(AssessmentClientException.class)
	ResponseEntity<ApiError> handleAssessment(AssessmentClientException exception, HttpServletRequest request) {
		String code = switch (exception.getCode()) {
			case "ASSESSMENT_VERSION_CONFLICT" -> "CONCURRENT_MODIFICATION";
			case "IDEMPOTENCY_KEY_CONFLICT" -> "DUPLICATE_REQUEST_CONFLICT";
			case "INVALID_ASSESSMENT_STATE" -> "INVALID_CONVERSATION_STATE";
			default -> exception.getCode();
		};
		return response(exception.getStatus(), code, exception.getMessage(), request);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
		String message = exception.getBindingResult().getFieldErrors().stream()
				.findFirst()
				.map(error -> error.getField() + ": " + error.getDefaultMessage())
				.orElse("The request is invalid.");
		return response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message, request);
	}

	@ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
	ResponseEntity<ApiError> handleMalformed(Exception exception, HttpServletRequest request) {
		return response(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "The request is malformed.", request);
	}

	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	ResponseEntity<ApiError> handleConcurrency(
			ObjectOptimisticLockingFailureException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.CONFLICT,
				"CONCURRENT_MODIFICATION",
				"The conversation was changed by another request.",
				request);
	}

	@ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
	ResponseEntity<ApiError> handleDatabase(Exception exception, HttpServletRequest request) {
		LOGGER.error("Conversation database operation failed", exception);
		return response(
				HttpStatus.SERVICE_UNAVAILABLE,
				"CONVERSATION_STORAGE_UNAVAILABLE",
				"Conversation storage is temporarily unavailable.",
				request);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiError> handleMissingEndpoint(NoResourceFoundException exception, HttpServletRequest request) {
		return response(HttpStatus.NOT_FOUND, "ENDPOINT_NOT_FOUND", "The endpoint was not found.", request);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handleUnexpected(Exception exception, HttpServletRequest request) {
		LOGGER.error("Unexpected conversation request failure", exception);
		return response(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"INTERNAL_ERROR",
				"The request could not be completed.",
				request);
	}

	private ResponseEntity<ApiError> response(
			HttpStatus status,
			String code,
			String message,
			HttpServletRequest request) {
		Object correlation = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
		return ResponseEntity.status(status).body(new ApiError(
				code,
				message,
				request.getRequestURI(),
				correlation == null ? null : correlation.toString(),
				Instant.now()));
	}
}
