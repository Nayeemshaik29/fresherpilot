package in.fresherpilot.auth;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Per-request account state for a JWT: does the user still exist, was the token issued before a "sign out
 * everywhere", and which privacy notice version did they accept. Cached for 30 seconds; writes evict immediately.
 */
@Component
public class UserGate {

	/** Bump when the privacy notice changes materially; every user must accept again. */
	public static final String PRIVACY_VERSION = "2026-12-04.2";

	private static final long TTL_MS = 30_000;

	record State(Instant tokensValidAfter, String privacyVersion, long loadedAt) {
	}

	private final JdbcClient jdbc;

	private final Map<UUID, Optional<State>> cache = new ConcurrentHashMap<>();

	UserGate(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Optional<State> state(UUID userId) {
		Optional<State> cached = cache.get(userId);
		if (cached != null && cached.isPresent() && System.currentTimeMillis() - cached.get().loadedAt() < TTL_MS) {
			return cached;
		}
		// Unknown/deleted users are never cached, so a deleted account is rejected on its very next request.
		Optional<State> fresh = jdbc.sql("SELECT tokens_valid_after, privacy_version FROM users WHERE id = ?").param(userId)
			.query((rs, n) -> new State(rs.getTimestamp(1) == null ? null : rs.getTimestamp(1).toInstant(), rs.getString(2),
					System.currentTimeMillis()))
			.optional();
		if (fresh.isPresent()) {
			cache.put(userId, fresh);
			if (cache.size() > 50_000) {
				cache.clear();
			}
		}
		return fresh;
	}

	public boolean hasConsented(UUID userId) {
		return state(userId).map(s -> PRIVACY_VERSION.equals(s.privacyVersion())).orElse(false);
	}

	/** Call after changing consent, revoking tokens or deleting the user. */
	public void evict(UUID userId) {
		cache.remove(userId);
	}

	/** Rejects tokens of deleted users and tokens issued before the user's last "sign out everywhere". */
	OAuth2TokenValidator<Jwt> validator() {
		return jwt -> {
			UUID id;
			try {
				id = UUID.fromString(jwt.getSubject());
			}
			catch (IllegalArgumentException | NullPointerException e) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Bad subject", null));
			}
			Optional<State> s = state(id);
			if (s.isEmpty()) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Account no longer exists", null));
			}
			Instant after = s.get().tokensValidAfter();
			if (after != null && jwt.getIssuedAt() != null && jwt.getIssuedAt().isBefore(after)) {
				return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Token was revoked", null));
			}
			return OAuth2TokenValidatorResult.success();
		};
	}

}
