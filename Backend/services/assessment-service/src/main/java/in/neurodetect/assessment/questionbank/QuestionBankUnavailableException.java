package in.neurodetect.assessment.questionbank;

public class QuestionBankUnavailableException extends RuntimeException {
	private final String errorCode;

	public QuestionBankUnavailableException(String message, Throwable cause) {
		this("QUESTION_BANK_UNAVAILABLE", message, cause);
	}

	public QuestionBankUnavailableException(String errorCode, String message, Throwable cause) {
		super(message, cause);
		this.errorCode = errorCode;
	}

	public String getErrorCode() {
		return errorCode;
	}
}
