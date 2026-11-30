package in.fresherpilot.notify;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.notify.PushGateway.Result;
import in.fresherpilot.notify.PushGateway.Subscription;

/** Digest preferences, push subscriptions, test pushes and signed unsubscribe links. */
@Service
public class NotificationService {

	private final JdbcClient jdbc;

	private final PushGateway push;

	private final EmailSender email;

	private final AuditService audit;

	private final byte[] unsubscribeKey;

	NotificationService(JdbcClient jdbc, PushGateway push, EmailSender email, AuditService audit, AuthProperties auth) {
		this.jdbc = jdbc;
		this.push = push;
		this.email = email;
		this.audit = audit;
		byte[] key = new byte[32];
		if (auth.jwtSecret() != null && !auth.jwtSecret().isBlank()) {
			// Derive a separate key so unsubscribe signatures can never be confused with JWTs.
			key = WebPushCrypto.hmac(Base64.getDecoder().decode(auth.jwtSecret().trim()), "unsubscribe-v1".getBytes(StandardCharsets.US_ASCII));
		}
		else {
			new SecureRandom().nextBytes(key);
		}
		this.unsubscribeKey = key;
	}

	public record Settings(boolean pushAvailable, String vapidPublicKey, boolean emailAvailable, boolean digestPush,
			boolean digestEmail, int digestHour, int devices) {
	}

	@Transactional(readOnly = true)
	public Settings settings(UUID userId) {
		record Row(boolean push, boolean email, int hour) {
		}
		Row r = jdbc.sql("SELECT digest_push, digest_email, digest_hour FROM notification_settings WHERE user_id = ?").param(userId)
			.query((rs, n) -> new Row(rs.getBoolean(1), rs.getBoolean(2), rs.getInt(3))).optional().orElse(new Row(true, false, 8));
		int devices = jdbc.sql("SELECT count(*) FROM push_subscriptions WHERE user_id = ?").param(userId).query(Integer.class).single();
		return new Settings(push.available(), push.publicKey(), email.available(), r.push(), r.email(), r.hour(), devices);
	}

	@Transactional
	public Settings update(UUID userId, Boolean digestPush, Boolean digestEmail, Integer digestHour) {
		Settings before = settings(userId);
		boolean newEmail = digestEmail != null ? digestEmail : before.digestEmail();
		if (newEmail && !email.available()) {
			throw new BadRequestException("email_unavailable", "Email digests aren't set up on this server yet.");
		}
		jdbc.sql("""
				INSERT INTO notification_settings (user_id, digest_push, digest_email, digest_hour) VALUES (?, ?, ?, ?)
				ON CONFLICT (user_id) DO UPDATE SET digest_push = EXCLUDED.digest_push, digest_email = EXCLUDED.digest_email,
				    digest_hour = EXCLUDED.digest_hour
				""").params(userId, digestPush != null ? digestPush : before.digestPush(), newEmail,
				digestHour != null ? digestHour : before.digestHour()).update();
		if (newEmail != before.digestEmail()) {
			audit.record(userId, newEmail ? "DIGEST_EMAIL_OPT_IN" : "DIGEST_EMAIL_OPT_OUT", null);
		}
		return settings(userId);
	}

	@Transactional
	public void subscribe(UUID userId, String endpoint, String p256dh, String auth) {
		if (!push.available()) {
			throw new BadRequestException("push_unavailable", "Notifications aren't set up on this server yet.");
		}
		if (!WebPushSender.allowedEndpoint(endpoint)) {
			throw new BadRequestException("bad_push_endpoint", "This browser's push service isn't supported.");
		}
		try {
			Base64.Decoder d = Base64.getUrlDecoder();
			if (d.decode(p256dh).length != 65 || d.decode(auth).length != 16) {
				throw new IllegalArgumentException();
			}
		}
		catch (IllegalArgumentException e) {
			throw new BadRequestException("bad_push_keys", "Invalid push subscription keys.");
		}
		// An endpoint belongs to one browser; if another account used it before, it moves to this user.
		jdbc.sql("""
				INSERT INTO push_subscriptions (user_id, endpoint, p256dh, auth) VALUES (?, ?, ?, ?)
				ON CONFLICT (endpoint) DO UPDATE SET user_id = EXCLUDED.user_id, p256dh = EXCLUDED.p256dh, auth = EXCLUDED.auth
				""").params(userId, endpoint, p256dh, auth).update();
		audit.record(userId, "PUSH_SUBSCRIBED", hostOf(endpoint));
	}

	@Transactional
	public void unsubscribe(UUID userId, String endpoint) {
		jdbc.sql("DELETE FROM push_subscriptions WHERE user_id = ? AND endpoint = ?").params(userId, endpoint).update();
	}

	/** Sends to every device of the user; drops subscriptions the push service says are gone. Returns how many got it. */
	public int pushToUser(UUID userId, String jsonPayload) {
		record Row(long id, Subscription sub) {
		}
		List<Row> subs = jdbc.sql("SELECT id, endpoint, p256dh, auth FROM push_subscriptions WHERE user_id = ?").param(userId)
			.query((rs, n) -> new Row(rs.getLong(1), new Subscription(rs.getString(2), rs.getString(3), rs.getString(4)))).list();
		int sent = 0;
		for (Row r : subs) {
			Result res = push.send(r.sub(), jsonPayload);
			if (res == Result.SENT) {
				sent++;
				jdbc.sql("UPDATE push_subscriptions SET last_success_at = now() WHERE id = ?").param(r.id()).update();
			}
			else if (res == Result.GONE) {
				jdbc.sql("DELETE FROM push_subscriptions WHERE id = ?").param(r.id()).update();
			}
		}
		return sent;
	}

	// ---------------------------------------------------------------- signed one-click unsubscribe

	String unsubscribeSignature(UUID userId) {
		return HexFormat.of().formatHex(WebPushCrypto.hmac(unsubscribeKey, userId.toString().getBytes(StandardCharsets.US_ASCII)));
	}

	/** @return true when the signature was valid and email digests are now off */
	@Transactional
	public boolean unsubscribeEmail(String userId, String signature) {
		UUID id;
		try {
			id = UUID.fromString(userId);
		}
		catch (IllegalArgumentException e) {
			return false;
		}
		if (signature == null || !MessageDigest.isEqual(unsubscribeSignature(id).getBytes(StandardCharsets.US_ASCII),
				signature.getBytes(StandardCharsets.US_ASCII))) {
			return false;
		}
		int n = jdbc.sql("UPDATE notification_settings SET digest_email = false WHERE user_id = ?").param(id).update();
		if (n > 0) {
			audit.record(id, "DIGEST_EMAIL_OPT_OUT", "unsubscribe link");
		}
		return true;
	}

	private static String hostOf(String endpoint) {
		try {
			return java.net.URI.create(endpoint).getHost();
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

}
