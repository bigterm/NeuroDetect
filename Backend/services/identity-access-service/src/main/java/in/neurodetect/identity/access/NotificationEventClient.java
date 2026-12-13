package in.neurodetect.identity.access;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationEventClient {

	private static final Logger log = LoggerFactory.getLogger(NotificationEventClient.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final RestClient restClient;
	private final String serviceKey;
	private final boolean enabled;

	public NotificationEventClient(
			@Value("${neurodetect.services.notification-url:http://127.0.0.1:8088}") String notificationUrl,
			@Value("${neurodetect.internal.notification-api-key:notification-service-internal-secret-2026}") String serviceKey,
			@Value("${neurodetect.notifications.enabled:true}") boolean enabled) {
		this.serviceKey = serviceKey;
		this.enabled = enabled;
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
		JdkClientHttpRequestFactory rf = new JdkClientHttpRequestFactory(http);
		rf.setReadTimeout(Duration.ofSeconds(3));
		this.restClient = RestClient.builder().baseUrl(notificationUrl).requestFactory(rf).build();
	}

	public void emit(
			String eventId,
			String eventType,
			List<String> recipientUserIds,
			String relatedResourceType,
			String relatedResourceId,
			String recipientRoleHint) {
		if (!enabled || recipientUserIds == null || recipientUserIds.isEmpty()) {
			return;
		}
		try {
			Map<String, Object> envelope = new LinkedHashMap<>();
			envelope.put("eventId", eventId);
			envelope.put("eventType", eventType);
			envelope.put("eventVersion", 1);
			envelope.put("occurredAt", Instant.now().toString());
			envelope.put("producerService", "identity-access-service");
			envelope.put("correlationId", UUID.randomUUID().toString());
			envelope.put("recipientUserIds", recipientUserIds);
			envelope.put("relatedResourceType", relatedResourceType);
			envelope.put("relatedResourceId", relatedResourceId);
			envelope.put("recipientRoleHint", recipientRoleHint);
			envelope.put("payload", Map.of());

			restClient.post()
					.uri("/api/v1/notifications/internal/events")
					.header(SERVICE_KEY_HEADER, serviceKey)
					.contentType(MediaType.APPLICATION_JSON)
					.body(envelope)
					.retrieve()
					.toBodilessEntity();
		} catch (Exception ex) {
			log.warn("Non-blocking notification emit failed for {} ({}): {}", eventType, eventId, ex.getMessage());
		}
	}
}
