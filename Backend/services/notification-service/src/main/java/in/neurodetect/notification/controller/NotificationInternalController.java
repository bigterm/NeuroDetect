package in.neurodetect.notification.controller;

import static in.neurodetect.notification.dto.NotificationModels.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import in.neurodetect.notification.exception.ApiException;
import in.neurodetect.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications/internal")
public class NotificationInternalController {

	public static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final NotificationService notificationService;
	private final byte[] expectedKey;

	public NotificationInternalController(
			NotificationService notificationService,
			@Value("${neurodetect.internal.api-key:notification-service-internal-secret-2026}") String apiKey) {
		this.notificationService = notificationService;
		this.expectedKey = apiKey == null ? new byte[0] : apiKey.getBytes(StandardCharsets.UTF_8);
	}

	@PostMapping("/events")
	public ResponseEntity<EventIngestionResponse> ingestEvent(
			@RequestHeader(name = SERVICE_KEY_HEADER, required = false) String serviceKey,
			@Valid @RequestBody NotificationEventEnvelope envelope) {
		verifyServiceKey(serviceKey);
		EventIngestionResponse response = notificationService.ingestEvent(envelope);
		return ResponseEntity.ok(response);
	}

	private void verifyServiceKey(String suppliedKey) {
		byte[] supplied = suppliedKey == null ? new byte[0] : suppliedKey.getBytes(StandardCharsets.UTF_8);
		if (expectedKey.length == 0 || supplied.length == 0 || !MessageDigest.isEqual(expectedKey, supplied)) {
			throw new ApiException(
					"SERVICE_AUTHORIZATION_REQUIRED",
					"Service authorization is required for internal notification event ingestion.",
					HttpStatus.FORBIDDEN);
		}
	}
}
