package in.neurodetect.assessment.questionbank;

public class InvalidQuestionContentException extends RuntimeException {

	private final String errorCode;

	public InvalidQuestionContentException(String errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public String getErrorCode() {
		return errorCode;
	}
}
