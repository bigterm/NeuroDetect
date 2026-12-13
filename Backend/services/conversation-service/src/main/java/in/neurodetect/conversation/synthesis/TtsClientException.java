package in.neurodetect.conversation.synthesis;

import in.neurodetect.conversation.exception.ApiException;
import org.springframework.http.HttpStatus;

public class TtsClientException extends ApiException {

	public TtsClientException(String code, String message, HttpStatus status) {
		super(code, message, status);
	}

	public TtsClientException(String code, String message, HttpStatus status, Throwable cause) {
		super(code, message, status);
		initCause(cause);
	}
}

