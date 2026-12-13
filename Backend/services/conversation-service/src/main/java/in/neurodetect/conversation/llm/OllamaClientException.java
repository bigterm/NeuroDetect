package in.neurodetect.conversation.llm;

public class OllamaClientException extends RuntimeException {

	private final String errorCode;
	private final boolean retryable;

	public OllamaClientException(String errorCode, String message, boolean retryable, Throwable cause) {
		super(message, cause);
		this.errorCode = errorCode;
		this.retryable = retryable;
	}

	public OllamaClientException(String errorCode, String message) {
		this(errorCode, message, false, null);
	}

	public String getErrorCode() {
		return errorCode;
	}

	public boolean isRetryable() {
		return retryable;
	}
}
