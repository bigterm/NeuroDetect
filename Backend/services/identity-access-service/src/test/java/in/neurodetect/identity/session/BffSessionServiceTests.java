package in.neurodetect.identity.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import in.neurodetect.identity.session.SessionModels.CreateSession;
import in.neurodetect.identity.session.SessionModels.CreatedSession;
import in.neurodetect.identity.session.SessionModels.StoredSession;
import in.neurodetect.identity.session.SessionModels.UpdateSession;
import in.neurodetect.identity.support.PostgreSqlIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

class BffSessionServiceTests extends PostgreSqlIntegrationTest {

	@Autowired
	private BffSessionService service;

	@Autowired
	private JdbcTemplate jdbc;

	// ---- helpers ----

	private CreateSession validRequest() {
		Instant now = Instant.now();
		return new CreateSession(
				"sub-test-user",
				"access.token.value",
				"refresh.token.value",
				"id.token.value",
				now.plusSeconds(300),
				now.plusSeconds(43200)
		);
	}

	// ---- create + get ----

	@Test
	void create_returns_session_id_and_expiry() {
		CreatedSession created = service.create(validRequest());
		assertThat(created.sessionId()).isNotBlank();
		assertThat(created.expiresAt()).isAfter(Instant.now());
	}

	@Test
	void get_returns_stored_session_for_valid_id() {
		CreatedSession created = service.create(validRequest());
		StoredSession stored = service.get(created.sessionId());
		assertThat(stored).isNotNull();
		assertThat(stored.subject()).isEqualTo("sub-test-user");
		assertThat(stored.accessToken()).isEqualTo("access.token.value");
		assertThat(stored.refreshToken()).isEqualTo("refresh.token.value");
		assertThat(stored.idToken()).isEqualTo("id.token.value");
	}

	@Test
	void get_returns_null_for_unknown_session() {
		assertThat(service.get("not-a-real-session-id")).isNull();
	}

	@Test
	void create_rejects_already_expired_access_token() {
		Instant past = Instant.now().minusSeconds(1);
		CreateSession req = new CreateSession("sub", "tok", null, null, past, Instant.now().plusSeconds(43200));
		assertThatThrownBy(() -> service.create(req))
				.isInstanceOf(IllegalArgumentException.class);
	}

	// ---- update ----

	@Test
	void update_replaces_tokens_in_stored_session() {
		CreatedSession created = service.create(validRequest());
		Instant futureAccess = Instant.now().plusSeconds(600);
		Instant futureSession = Instant.now().plusSeconds(43200);
		service.update(created.sessionId(), new UpdateSession("new.access", "new.refresh", "new.id", futureAccess, futureSession));
		StoredSession stored = service.get(created.sessionId());
		assertThat(stored).isNotNull();
		assertThat(stored.accessToken()).isEqualTo("new.access");
		assertThat(stored.refreshToken()).isEqualTo("new.refresh");
		assertThat(stored.idToken()).isEqualTo("new.id");
	}

	@Test
	void update_throws_for_nonexistent_session() {
		Instant future = Instant.now().plusSeconds(300);
		assertThatThrownBy(() -> service.update("no-such-session",
				new UpdateSession("tok", null, null, future, future.plusSeconds(43200))))
				.isInstanceOf(IllegalArgumentException.class);
	}

	// ---- delete ----

	@Test
	void delete_returns_true_and_session_is_gone() {
		CreatedSession created = service.create(validRequest());
		boolean deleted = service.delete(created.sessionId());
		assertThat(deleted).isTrue();
		assertThat(service.get(created.sessionId())).isNull();
	}

	@Test
	void delete_returns_false_for_unknown_session() {
		assertThat(service.delete("does-not-exist")).isFalse();
	}

	// ---- encryption roundtrip ----

	@Test
	void tokens_are_not_stored_in_plaintext_in_database() {
		CreatedSession created = service.create(validRequest());

		// Read raw ciphertext directly from DB (bypasses the service's decryption)
		String rawAccessToken = jdbc.queryForObject(
				"select encrypted_access_token from bff_sessions where session_hash = ?",
				String.class,
				sha256Hex(created.sessionId())
		);

		// The raw column must differ from plaintext — it is AES-GCM ciphertext
		assertThat(rawAccessToken).isNotEqualTo("access.token.value");
		assertThat(rawAccessToken).isNotBlank();

		// And the service must still round-trip correctly
		StoredSession stored = service.get(created.sessionId());
		assertThat(stored).isNotNull();
		assertThat(stored.accessToken()).isEqualTo("access.token.value");
	}

	private static String sha256Hex(String input) {
		try {
			byte[] hash = java.security.MessageDigest.getInstance("SHA-256")
					.digest(input.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
			return java.util.HexFormat.of().formatHex(hash);
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
