package in.neurodetect.questionbank.exception;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiError> handleApiException(ApiException exception, HttpServletRequest request) {
		return response(exception.getStatus(), exception.getCode(), exception.getMessage(), request);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ResponseEntity<ApiError> handleTypeMismatch(
			MethodArgumentTypeMismatchException exception,
			HttpServletRequest request) {
		String code = "INVALID_REQUEST";
		String message = "The request contains an invalid parameter.";
		if ("page".equals(exception.getName()) || "size".equals(exception.getName())) {
			code = "INVALID_PAGINATION";
			message = "Page must be zero or greater and size must be between 1 and 100.";
		}
		return response(HttpStatus.BAD_REQUEST, code, message, request);
	}

	@ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
	ResponseEntity<ApiError> handleDatabaseFailure(Exception exception, HttpServletRequest request) {
		LOGGER.error("Database operation failed", exception);
		return response(
				HttpStatus.SERVICE_UNAVAILABLE,
				"DATABASE_UNAVAILABLE",
				"The question bank is temporarily unavailable.",
				request);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiError> handleMissingEndpoint(
			NoResourceFoundException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.NOT_FOUND,
				"ENDPOINT_NOT_FOUND",
				"The requested endpoint was not found.",
				request);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handleUnexpectedFailure(Exception exception, HttpServletRequest request) {
		LOGGER.error("Unexpected request failure", exception);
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
		Object correlationId = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
		ApiError error = new ApiError(
				code,
				message,
				request.getRequestURI(),
				correlationId == null ? null : correlationId.toString(),
				Instant.now());
		return ResponseEntity.status(status).body(error);
	}
}
