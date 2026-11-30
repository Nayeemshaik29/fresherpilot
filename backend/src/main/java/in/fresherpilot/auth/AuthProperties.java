package in.fresherpilot.auth;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param jwtSecret base64 HMAC key (≥32 bytes). Blank → random per boot (dev only; tokens die on restart).
 * @param tokenTtl how long an access token lives
 * @param frontendUrl where the OAuth success redirect sends the browser
 * @param allowedOrigins CORS origins allowed to call /api
 * @param devLogin enables POST /api/auth/dev-login (local dev and e2e only, never in prod)
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(String jwtSecret, Duration tokenTtl, String frontendUrl, List<String> allowedOrigins,
		boolean devLogin, Google google) {

	public record Google(String clientId, String clientSecret) {

		public boolean configured() {
			return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
		}

	}

}
