package in.neurodetect.identity.session;

import static in.neurodetect.identity.session.SessionModels.*;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/v1/bff-sessions")
public class BffSessionController {
	private final BffSessionService sessions;
	public BffSessionController(BffSessionService sessions) { this.sessions = sessions; }

	@PostMapping
	CreatedSession create(@Valid @RequestBody CreateSession request) { return sessions.create(request); }
	@GetMapping("/{sessionId}")
	ResponseEntity<StoredSession> get(@PathVariable String sessionId) {
		StoredSession session = sessions.get(sessionId); return session == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(session);
	}
	@PutMapping("/{sessionId}")
	ResponseEntity<Void> update(@PathVariable String sessionId, @Valid @RequestBody UpdateSession request) {
		sessions.update(sessionId, request); return ResponseEntity.noContent().build();
	}
	@DeleteMapping("/{sessionId}")
	ResponseEntity<Void> delete(@PathVariable String sessionId) {
		sessions.delete(sessionId); return ResponseEntity.noContent().build();
	}
}
