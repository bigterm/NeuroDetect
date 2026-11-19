package in.neurodetect.questionbank.question;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import in.neurodetect.questionbank.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class ServiceApiKeyVerifier {

	private final byte[] expectedKey;

	public ServiceApiKeyVerifier(@Value("${question-bank.service-key:}") String serviceKey) {
		this.expectedKey = serviceKey == null ? new byte[0] : serviceKey.getBytes(StandardCharsets.UTF_8);
	}

	public void verify(String suppliedKey) {
		byte[] supplied = suppliedKey == null
				? new byte[0]
				: suppliedKey.getBytes(StandardCharsets.UTF_8);
		if (expectedKey.length == 0 || supplied.length == 0 || !MessageDigest.isEqual(expectedKey, supplied)) {
			throw new ApiException(
					"SERVICE_AUTHORIZATION_REQUIRED",
					"Service authorization is required for this operation.",
					HttpStatus.FORBIDDEN);
		}
	}
}
