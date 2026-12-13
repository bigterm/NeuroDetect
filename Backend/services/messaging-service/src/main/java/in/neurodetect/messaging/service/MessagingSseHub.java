package in.neurodetect.messaging.service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import in.neurodetect.messaging.dto.MessagingModels.MessageResponse;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
public class MessagingSseHub {

	private static final long TIMEOUT_MS = 30 * 60 * 1000L;
	private final Map<String, List<SseEmitter>> emitters = new ConcurrentHashMap<>();

	public SseEmitter register(String userId) {
		SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
		List<SseEmitter> list = emitters.computeIfAbsent(userId, ignored -> new CopyOnWriteArrayList<>());
		list.add(emitter);

		Runnable cleanup = () -> {
			list.remove(emitter);
			if (list.isEmpty()) {
				emitters.remove(userId, list);
			}
		};
		emitter.onCompletion(cleanup);
		emitter.onTimeout(cleanup);
		emitter.onError(ignored -> cleanup.run());

		try {
			emitter.send(SseEmitter.event().name("connected").data("ok"));
		} catch (IOException ex) {
			cleanup.run();
		}
		return emitter;
	}

	public void pushMessage(String recipientUserId, MessageResponse message) {
		List<SseEmitter> list = emitters.get(recipientUserId);
		if (list == null || list.isEmpty()) {
			return;
		}
		for (SseEmitter emitter : list) {
			try {
				emitter.send(SseEmitter.event().name("message").data(message));
			} catch (Exception ex) {
				list.remove(emitter);
			}
		}
	}

	@Scheduled(fixedRate = 25_000)
	public void heartbeat() {
		emitters.forEach((userId, list) -> {
			for (SseEmitter emitter : list) {
				try {
					emitter.send(SseEmitter.event().name("heartbeat").data("ok"));
				} catch (Exception ex) {
					list.remove(emitter);
				}
			}
		});
	}
}
