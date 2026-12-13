package in.neurodetect.notification.service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import in.neurodetect.notification.dto.NotificationModels.NotificationItemResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class NotificationSseHub {

	private static final Logger log = LoggerFactory.getLogger(NotificationSseHub.class);
	private static final long TIMEOUT_MS = 30 * 60 * 1000L;
	private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

	public SseEmitter register(String userId, long initialUnreadCount) {
		SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
		List<SseEmitter> userEmitters = emitters.computeIfAbsent(userId, ignored -> new CopyOnWriteArrayList<>());
		userEmitters.add(emitter);

		Runnable cleanup = () -> {
			userEmitters.remove(emitter);
			if (userEmitters.isEmpty()) {
				emitters.remove(userId, userEmitters);
			}
		};
		emitter.onCompletion(cleanup);
		emitter.onTimeout(cleanup);
		emitter.onError(ignored -> cleanup.run());

		try {
			emitter.send(SseEmitter.event()
					.name("connected")
					.data(Map.of("unreadCount", initialUnreadCount)));
		} catch (IOException ex) {
			cleanup.run();
		}
		return emitter;
	}

	public void pushNotification(String userId, NotificationItemResponse item, long unreadCount) {
		List<SseEmitter> userEmitters = emitters.get(userId);
		if (userEmitters == null || userEmitters.isEmpty()) {
			return;
		}
		for (SseEmitter emitter : userEmitters) {
			try {
				emitter.send(SseEmitter.event()
						.name("notification")
						.data(Map.of("notification", item, "unreadCount", unreadCount)));
			} catch (Exception ex) {
				userEmitters.remove(emitter);
				log.debug("Removed stale notification SSE emitter for user {}", userId);
			}
		}
	}

	public void pushUnreadCount(String userId, long unreadCount) {
		List<SseEmitter> userEmitters = emitters.get(userId);
		if (userEmitters == null || userEmitters.isEmpty()) {
			return;
		}
		for (SseEmitter emitter : userEmitters) {
			try {
				emitter.send(SseEmitter.event()
						.name("unread-count")
						.data(Map.of("unreadCount", unreadCount)));
			} catch (Exception ex) {
				userEmitters.remove(emitter);
			}
		}
	}

	@Scheduled(fixedRate = 25_000)
	public void heartbeat() {
		emitters.forEach((userId, userEmitters) -> {
			for (SseEmitter emitter : userEmitters) {
				try {
					emitter.send(SseEmitter.event().name("heartbeat").data("ok"));
				} catch (Exception ex) {
					userEmitters.remove(emitter);
				}
			}
		});
	}
}
