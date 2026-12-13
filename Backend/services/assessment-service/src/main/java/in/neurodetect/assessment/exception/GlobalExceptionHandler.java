package in.neurodetect.assessment.exception;

import java.time.Instant;

import in.neurodetect.assessment.questionbank.InvalidQuestionContentException;
import in.neurodetect.assessment.questionbank.QuestionBankUnavailableException;
import in.neurodetect.assessment.routing.RoutingPolicyUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
		String message = exception.getBindingResult().getFieldErrors().stream()
				.findFirst()
				.map(error -> error.getField() + ": " + error.getDefaultMessage())
				.orElse("The request is invalid.");
		return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", message, request);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ResponseEntity<ApiError> handleTypeMismatch(
			MethodArgumentTypeMismatchException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.BAD_REQUEST,
				"INVALID_REQUEST",
				"The request contains an invalid parameter.",
				request);
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ResponseEntity<ApiError> handleConcurrency(
			OptimisticLockingFailureException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.CONFLICT,
				"ASSESSMENT_VERSION_CONFLICT",
				"The assessment was changed by another request.",
				request);
	}

	@ExceptionHandler(QuestionBankUnavailableException.class)
	ResponseEntity<ApiError> handleQuestionBankUnavailable(
			QuestionBankUnavailableException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.SERVICE_UNAVAILABLE,
				exception.getErrorCode(),
				"Question Bank is temporarily unavailable.",
				request);
	}

	@ExceptionHandler(InvalidQuestionContentException.class)
	ResponseEntity<ApiError> handleInvalidQuestionContent(
			InvalidQuestionContentException exception,
			HttpServletRequest request) {
		HttpStatus status = switch (exception.getErrorCode()) {
			case "QUESTION_NOT_FOUND", "QUESTIONNAIRE_VERSION_NOT_FOUND", "TRANSLATION_UNAVAILABLE" ->
					HttpStatus.NOT_FOUND;
			case "MALFORMED_QUESTION_BANK_RESPONSE", "INVALID_QUESTION_BANK_RESPONSE" ->
					HttpStatus.BAD_GATEWAY;
			default -> HttpStatus.CONFLICT;
		};
		return response(status, exception.getErrorCode(), exception.getMessage(), request);
	}

	@ExceptionHandler(RoutingPolicyUnavailableException.class)
	ResponseEntity<ApiError> handlePolicyUnavailable(
			RoutingPolicyUnavailableException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.SERVICE_UNAVAILABLE,
				"UNAPPROVED_CLINICAL_POLICY",
				exception.getMessage(),
				request);
	}

	@ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
	ResponseEntity<ApiError> handleDatabase(Exception exception, HttpServletRequest request) {
		LOGGER.error("Assessment database operation failed", exception);
		return response(
				HttpStatus.SERVICE_UNAVAILABLE,
				"DATABASE_UNAVAILABLE",
				"Assessment storage is temporarily unavailable.",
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

	@ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
	ResponseEntity<ApiError> handleAccessDenied(
			org.springframework.security.access.AccessDeniedException exception,
			HttpServletRequest request) {
		return response(
				HttpStatus.FORBIDDEN,
				"ACCESS_DENIED",
				exception.getMessage() != null ? exception.getMessage() : "Access is denied.",
				request);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handleUnexpected(Exception exception, HttpServletRequest request) {
		LOGGER.error("Unexpected assessment request failure", exception);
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
		return ResponseEntity.status(status).body(new ApiError(
				code,
				message,
				request.getRequestURI(),
				correlationId == null ? null : correlationId.toString(),
				Instant.now()));
	}
}
