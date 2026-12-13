package in.neurodetect.identity.access;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.PRECONDITION_REQUIRED)
public class ConsentRequiredException extends RuntimeException {
	public ConsentRequiredException(String message) {
		super(message);
	}
}
