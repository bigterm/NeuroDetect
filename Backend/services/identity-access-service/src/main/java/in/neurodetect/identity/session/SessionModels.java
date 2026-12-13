package in.neurodetect.identity.session;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class SessionModels {
	private SessionModels() {}
	public record CreateSession(@NotBlank String subject, @NotBlank String accessToken, String refreshToken,
			String idToken, @NotNull Instant accessTokenExpiresAt, @NotNull Instant sessionExpiresAt) {}
	public record CreatedSession(String sessionId, Instant expiresAt) {}
	public record StoredSession(String subject, String accessToken, String refreshToken, String idToken,
			Instant accessTokenExpiresAt, Instant sessionExpiresAt) {}
	public record UpdateSession(@NotBlank String accessToken, String refreshToken, String idToken,
			@NotNull Instant accessTokenExpiresAt, @NotNull Instant sessionExpiresAt) {}
}
