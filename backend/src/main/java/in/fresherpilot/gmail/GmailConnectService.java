package in.fresherpilot.gmail;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.common.TokenCipher;
import in.fresherpilot.queue.TaskQueue;
import in.fresherpilot.user.UserService;

/**
 * Gmail connect / disconnect. Authorization-code flow with PKCE (S256) and a one-time, 10-minute state bound to the
 * signed-in user. Only gmail.readonly + gmail.compose are requested; the refresh token is stored AES-GCM encrypted.
 */
@Service
public class GmailConnectService {

	static final String SCOPES = String.join(" ", "openid", "email", GmailApi.SCOPE_READ, GmailApi.SCOPE_COMPOSE);

	private static final Logger log = LoggerFactory.getLogger(GmailConnectService.class);

	private final GmailApi gmail;

	private final GmailProperties props;

	private final AuthProperties auth;

	private final TokenCipher cipher;

	private final JdbcClient jdbc;

	private final AuditService audit;

	private final UserService users;

	private final TaskQueue queue;

	private final SecureRandom random = new SecureRandom();

	GmailConnectService(GmailApi gmail, GmailProperties props, AuthProperties auth, TokenCipher cipher, JdbcClient jdbc,
			AuditService audit, UserService users, TaskQueue queue) {
		this.gmail = gmail;
		this.props = props;
		this.auth = auth;
		this.cipher = cipher;
		this.jdbc = jdbc;
		this.audit = audit;
		this.users = users;
		this.queue = queue;
	}

	/** Gmail needs Google OAuth credentials and a token encryption key on the server. */
	public boolean available() {
		return auth.google().configured() && cipher.available();
	}

	public record Status(boolean available, boolean connected, String email, Instant lastSyncAt, boolean syncing) {
	}

	public Status status(UUID userId) {
		record Row(String email, Instant lastSync) {
		}
		Optional<Row> row = jdbc.sql("SELECT email, last_sync_at FROM gmail_accounts WHERE user_id = ?").param(userId)
			.query((rs, n) -> new Row(rs.getString(1), rs.getTimestamp(2) == null ? null : rs.getTimestamp(2).toInstant()))
			.optional();
		return new Status(available(), row.isPresent(), row.map(Row::email).orElse(null), row.map(Row::lastSync).orElse(null),
				queue.isActive(GmailTasks.syncKey(userId)));
	}

	public String connectUrl(UUID userId) {
		if (!available()) {
			throw new BadRequestException("gmail_unavailable", "Gmail connection isn't set up on this server yet.");
		}
		jdbc.sql("DELETE FROM oauth_states WHERE created_at < now() - interval '10 minutes'").update();
		String state = randomToken(32);
		String verifier = randomToken(48);
		jdbc.sql("INSERT INTO oauth_states (state, user_id, code_verifier) VALUES (?, ?, ?)").params(state, userId, verifier).update();
		Map<String, String> q = new java.util.LinkedHashMap<>();
		q.put("client_id", auth.google().clientId());
		q.put("redirect_uri", props.redirectUri());
		q.put("response_type", "code");
		q.put("scope", SCOPES);
		q.put("access_type", "offline");
		q.put("prompt", "consent");
		q.put("include_granted_scopes", "true");
		q.put("state", state);
		q.put("code_challenge", challenge(verifier));
		q.put("code_challenge_method", "S256");
		q.put("login_hint", users.get(userId).getEmail());
		return props.authUri() + "?" + q.entrySet().stream()
			.map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
			.collect(Collectors.joining("&"));
	}

	/** Handles Google's redirect. Returns the frontend path to send the browser to. */
	@Transactional
	public String callback(String code, String state, String error) {
		if (state == null) {
			return "/inbox?gmail=error";
		}
		record Pending(UUID userId, String verifier) {
		}
		Optional<Pending> pending = jdbc.sql("""
				DELETE FROM oauth_states WHERE state = ? AND created_at > now() - interval '10 minutes'
				RETURNING user_id, code_verifier
				""").param(state).query((rs, n) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2))).optional();
		if (pending.isEmpty()) {
			return "/inbox?gmail=expired";
		}
		UUID userId = pending.get().userId();
		if (error != null || code == null) {
			audit.record(userId, "GMAIL_CONNECT_DENIED", error);
			return "/inbox?gmail=denied";
		}
		GmailApi.Tokens tokens;
		try {
			tokens = gmail.exchangeCode(code, pending.get().verifier(), props.redirectUri());
		}
		catch (RuntimeException e) {
			log.warn("Gmail code exchange failed: {}", e.toString());
			return "/inbox?gmail=error";
		}
		if (!tokens.scope().contains(GmailApi.SCOPE_READ) || !tokens.scope().contains(GmailApi.SCOPE_COMPOSE)) {
			// Google lets users untick individual permissions on the consent screen.
			safeRevoke(tokens.refreshToken() != null ? tokens.refreshToken() : tokens.accessToken());
			audit.record(userId, "GMAIL_CONNECT_MISSING_SCOPES", null);
			return "/inbox?gmail=missing_scopes";
		}
		if (tokens.refreshToken() == null) {
			return "/inbox?gmail=error";
		}
		String email = gmail.profileEmail(tokens.accessToken());
		jdbc.sql("""
				INSERT INTO gmail_accounts (user_id, email, refresh_token_enc, scopes) VALUES (?, ?, ?, ?)
				ON CONFLICT (user_id) DO UPDATE SET email = EXCLUDED.email, refresh_token_enc = EXCLUDED.refresh_token_enc,
				    scopes = EXCLUDED.scopes, connected_at = now()
				""").params(userId, email, cipher.encrypt(tokens.refreshToken()), tokens.scope()).update();
		audit.record(userId, "GMAIL_CONNECTED", Domains.domainOf(email));
		queue.enqueue(GmailTasks.SYNC, userId.toString(), GmailTasks.syncKey(userId), Duration.ZERO);
		return "/inbox?gmail=connected";
	}

	/** Revokes Google access and hard-deletes the token and every stored email. */
	@Transactional
	public void disconnect(UUID userId) {
		jdbc.sql("SELECT refresh_token_enc FROM gmail_accounts WHERE user_id = ?").param(userId).query(String.class).optional()
			.ifPresent(enc -> safeRevoke(cipher.decrypt(enc)));
		jdbc.sql("DELETE FROM gmail_accounts WHERE user_id = ?").param(userId).update();
		jdbc.sql("DELETE FROM inbox_emails WHERE user_id = ?").param(userId).update();
		jdbc.sql("DELETE FROM gmail_seen WHERE user_id = ?").param(userId).update();
		audit.record(userId, "GMAIL_DISCONNECTED", null);
	}

	/** Decrypted refresh token, or empty if not connected. */
	Optional<String> refreshToken(UUID userId) {
		return jdbc.sql("SELECT refresh_token_enc FROM gmail_accounts WHERE user_id = ?").param(userId).query(String.class)
			.optional().map(cipher::decrypt);
	}

	private void safeRevoke(String token) {
		try {
			gmail.revoke(token);
		}
		catch (RuntimeException e) {
			log.info("Token revoke failed (continuing): {}", e.toString());
		}
	}

	private String randomToken(int bytes) {
		byte[] b = new byte[bytes];
		random.nextBytes(b);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
	}

	static String challenge(String verifier) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
