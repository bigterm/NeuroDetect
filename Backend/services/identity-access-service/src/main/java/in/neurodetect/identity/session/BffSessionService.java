package in.neurodetect.identity.session;

import static in.neurodetect.identity.session.SessionModels.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BffSessionService {
	private final JdbcTemplate jdbc;
	private final TokenCipher cipher;
	private final Duration maxLifetime;
	private final SecureRandom random = new SecureRandom();

	public BffSessionService(JdbcTemplate jdbc, TokenCipher cipher,
			@Value("${neurodetect.bff-session.max-lifetime:12h}") Duration maxLifetime) {
		this.jdbc = jdbc; this.cipher = cipher; this.maxLifetime = maxLifetime;
	}

	@Transactional
	public CreatedSession create(CreateSession request) {
		Instant now = Instant.now();
		Instant sessionExpiry = earliest(request.sessionExpiresAt(), now.plus(maxLifetime));
		if (!request.accessTokenExpiresAt().isAfter(now) || !sessionExpiry.isAfter(now)) throw new IllegalArgumentException("Token/session is already expired");
		byte[] randomBytes = new byte[32]; random.nextBytes(randomBytes);
		String sessionId = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
		jdbc.update("insert into bff_sessions (session_hash,subject,encrypted_access_token,encrypted_refresh_token,encrypted_id_token,access_token_expires_at,session_expires_at,created_at,last_seen_at) values (?,?,?,?,?,?,?,?,?)",
				hash(sessionId), request.subject(), cipher.encrypt(request.accessToken()), cipher.encrypt(request.refreshToken()),
				cipher.encrypt(request.idToken()), Timestamp.from(request.accessTokenExpiresAt()), Timestamp.from(sessionExpiry),
				Timestamp.from(now), Timestamp.from(now));
		return new CreatedSession(sessionId, sessionExpiry);
	}

	@Transactional
	public StoredSession get(String sessionId) {
		try {
			StoredSession result = jdbc.queryForObject("select * from bff_sessions where session_hash=? and session_expires_at>now()",
					(rs, n) -> new StoredSession(rs.getString("subject"), cipher.decrypt(rs.getString("encrypted_access_token")),
							cipher.decrypt(rs.getString("encrypted_refresh_token")), cipher.decrypt(rs.getString("encrypted_id_token")),
							toInstant(rs.getTimestamp("access_token_expires_at")), toInstant(rs.getTimestamp("session_expires_at"))), hash(sessionId));
			jdbc.update("update bff_sessions set last_seen_at=now() where session_hash=?", hash(sessionId));
			return result;
		} catch (EmptyResultDataAccessException ex) { return null; }
	}

	@Transactional
	public boolean delete(String sessionId) { return jdbc.update("delete from bff_sessions where session_hash=?", hash(sessionId)) == 1; }

	@Transactional
	@org.springframework.scheduling.annotation.Scheduled(fixedRate = 3600000)
	public int purgeExpiredSessions() {
		return jdbc.update("delete from bff_sessions where session_expires_at < now()");
	}

	@Transactional
	public void update(String sessionId, UpdateSession request) {
		Instant now = Instant.now();
		Instant expiry = earliest(request.sessionExpiresAt(), now.plus(maxLifetime));
		int changed = jdbc.update("update bff_sessions set encrypted_access_token=?,encrypted_refresh_token=?,encrypted_id_token=?,access_token_expires_at=?,session_expires_at=?,last_seen_at=? where session_hash=? and session_expires_at>now()",
				cipher.encrypt(request.accessToken()), cipher.encrypt(request.refreshToken()), cipher.encrypt(request.idToken()),
				Timestamp.from(request.accessTokenExpiresAt()), Timestamp.from(expiry), Timestamp.from(now), hash(sessionId));
		if (changed != 1) throw new IllegalArgumentException("Session not found or expired");
	}

	private Instant earliest(Instant first, Instant second) { return first.isBefore(second) ? first : second; }
	private Instant toInstant(Timestamp ts) { return ts == null ? null : ts.toInstant(); }
	private String hash(String sessionId) {
		try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.US_ASCII))); }
		catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
	}
}
