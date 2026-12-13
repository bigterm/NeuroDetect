package in.neurodetect.conversation.assessmentclient;

import org.springframework.http.HttpStatus;

public class AssessmentClientException extends RuntimeException {

	private final String code;
	private final HttpStatus status;
	private final boolean outcomeUnknown;

	public AssessmentClientException(
			String code,
			String message,
			HttpStatus status,
			boolean outcomeUnknown,
			Throwable cause) {
		super(message, cause);
		this.code = code;
		this.status = status;
		this.outcomeUnknown = outcomeUnknown;
	}

	public String getCode() { return code; }
	public HttpStatus getStatus() { return status; }
	public boolean isOutcomeUnknown() { return outcomeUnknown; }
}
