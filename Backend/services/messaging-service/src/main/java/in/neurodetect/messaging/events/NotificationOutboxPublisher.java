package in.neurodetect.messaging.events;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import in.neurodetect.messaging.entity.OutboxEventRecord;
import in.neurodetect.messaging.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@Component
public class NotificationOutboxPublisher {

	private static final Logger log = LoggerFactory.getLogger(NotificationOutboxPublisher.class);
	private static final String SERVICE_KEY_HEADER = "X-NeuroDetect-Service-Key";

	private final OutboxEventRepository outboxRepository;
	private final RestClient notificationClient;
	private final String notificationServiceKey;

	public NotificationOutboxPublisher(
			OutboxEventRepository outboxRepository,
			@Value("${neurodetect.services.notification-url:http://127.0.0.1:8088}") String notificationUrl,
			@Value("${neurodetect.internal.notification-api-key:notification-service-internal-secret-2026}") String notificationServiceKey) {
		this.outboxRepository = outboxRepository;
		this.notificationServiceKey = notificationServiceKey;
		HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
		JdkClientHttpRequestFactory rf = new JdkClientHttpRequestFactory(http);
		rf.setReadTimeout(Duration.ofSeconds(3));
		this.notificationClient = RestClient.builder().baseUrl(notificationUrl).requestFactory(rf).build();
	}

	@Scheduled(fixedDelay = 3_000)
	@Transactional
	public void publishPendingEvents() {
		Instant now = Instant.now();
		List<OutboxEventRecord> pending = outboxRepository.findPendingForDelivery(now, PageRequest.of(0, 25));
		for (OutboxEventRecord event : pending) {
			try {
				notificationClient.post()
						.uri("/api/v1/notifications/internal/events")
						.header(SERVICE_KEY_HEADER, notificationServiceKey)
						.contentType(MediaType.APPLICATION_JSON)
						.body(event.getPayloadJson())
						.retrieve()
						.toBodilessEntity();
				event.markPublished(Instant.now());
				outboxRepository.save(event);
			} catch (Exception ex) {
				event.markFailedAttempt(ex.getMessage(), Instant.now());
				outboxRepository.save(event);
				log.warn("Outbox delivery attempt {} failed for event {}: {}",
						event.getAttemptCount(), event.getId(), ex.getMessage());
			}
		}
	}
}
