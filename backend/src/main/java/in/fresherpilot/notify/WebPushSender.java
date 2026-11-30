package in.fresherpilot.notify;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends one encrypted Web Push message. Endpoints are browser-provided URLs, so only known push services are allowed
 * (prevents the server being used to POST to arbitrary hosts, i.e. SSRF).
 */
public class WebPushSender implements PushGateway {

	/** Chrome/Edge/Android (FCM), Firefox (Mozilla autopush), Safari/iOS (Apple), legacy Edge (WNS). */
	private static final List<String> ALLOWED_HOSTS = List.of("fcm.googleapis.com", ".push.services.mozilla.com",
			"web.push.apple.com", ".push.apple.com", ".notify.windows.com");

	private static final Logger log = LoggerFactory.getLogger(WebPushSender.class);

	private final HttpClient http;

	private final PrivateKey vapidPrivate;

	private final String vapidPublic;

	private final String subject;

	WebPushSender(HttpClient http, String vapidPublicB64, String vapidPrivateB64, String subject) throws GeneralSecurityException {
		this.http = http;
		this.vapidPublic = vapidPublicB64;
		this.vapidPrivate = WebPushCrypto.decodePrivate(Base64.getUrlDecoder().decode(vapidPrivateB64));
		this.subject = subject;
		// Fail fast on a malformed public key.
		WebPushCrypto.decodePublic(Base64.getUrlDecoder().decode(vapidPublicB64));
	}

	public static boolean allowedEndpoint(String endpoint) {
		try {
			URI u = URI.create(endpoint);
			if (!"https".equals(u.getScheme()) || u.getHost() == null || (u.getPort() != -1 && u.getPort() != 443)
					|| u.getUserInfo() != null) {
				return false;
			}
			String host = u.getHost().toLowerCase(Locale.ROOT);
			return ALLOWED_HOSTS.stream().anyMatch(h -> h.startsWith(".") ? host.endsWith(h) : host.equals(h));
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}

	@Override
	public boolean available() {
		return true;
	}

	@Override
	public String publicKey() {
		return vapidPublic;
	}

	@Override
	public Result send(Subscription sub, String jsonPayload) {
		if (!allowedEndpoint(sub.endpoint())) {
			return Result.GONE;
		}
		try {
			Base64.Decoder d = Base64.getUrlDecoder();
			byte[] body = WebPushCrypto.encrypt(jsonPayload.getBytes(StandardCharsets.UTF_8), d.decode(sub.p256dh()), d.decode(sub.auth()));
			URI uri = URI.create(sub.endpoint());
			String audience = uri.getScheme() + "://" + uri.getHost();
			long exp = Instant.now().plus(Duration.ofHours(12)).getEpochSecond();
			HttpRequest req = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(15))
				.header("Content-Encoding", "aes128gcm")
				.header("Content-Type", "application/octet-stream")
				.header("TTL", "86400")
				.header("Urgency", "normal")
				.header("Authorization", WebPushCrypto.vapidAuthorization(audience, subject, exp, vapidPrivate, vapidPublic))
				.POST(HttpRequest.BodyPublishers.ofByteArray(body))
				.build();
			int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
			if (status == 404 || status == 410) {
				return Result.GONE; // subscription expired or user turned notifications off
			}
			if (status >= 200 && status < 300) {
				return Result.SENT;
			}
			log.info("Push service returned {} for {}", status, uri.getHost());
			return Result.FAILED;
		}
		catch (IllegalArgumentException e) {
			return Result.GONE; // malformed keys: drop the subscription
		}
		catch (Exception e) {
			if (e instanceof InterruptedException) {
				Thread.currentThread().interrupt();
			}
			log.info("Push send failed: {}", e.toString());
			return Result.FAILED;
		}
	}

}
