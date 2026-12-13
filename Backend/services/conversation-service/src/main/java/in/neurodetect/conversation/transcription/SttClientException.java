package in.neurodetect.conversation.transcription;

import in.neurodetect.conversation.exception.ApiException;
import org.springframework.http.HttpStatus;

public class SttClientException extends ApiException {

	public SttClientException(String code, String message, HttpStatus status) {
		super(code, message, status);
	}

	public SttClientException(String code, String message, HttpStatus status, Throwable cause) {
		super(code, message, status);
		initCause(cause);
	}
}

