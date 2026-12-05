package in.fresherpilot.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.billing.BillingProperties;

/**
 * Refuses to start a "prod" (staging or production) backend with unsafe settings, so a missing secret or a leftover
 * dev flag fails the deploy loudly instead of running insecurely.
 */
@Component
@Profile("prod")
class ProdSafetyCheck implements SmartInitializingSingleton {

	private final AuthProperties auth;

	private final String tokenKey;

	private final String dbPassword;

	private final BillingProperties billing;

	private final String appEnv;

	ProdSafetyCheck(AuthProperties auth, @Value("${app.security.token-encryption-key:}") String tokenKey,
			@Value("${spring.datasource.password:}") String dbPassword, BillingProperties billing, @Value("${APP_ENV:production}") String appEnv) {
		this.auth = auth;
		this.tokenKey = tokenKey;
		this.dbPassword = dbPassword;
		this.billing = billing;
		this.appEnv = appEnv;
	}

	@Override
	public void afterSingletonsInstantiated() {
		List<String> problems = problems();
		if (!problems.isEmpty()) {
			throw new IllegalStateException("Unsafe production configuration:\n - " + String.join("\n - ", problems));
		}
	}

	List<String> problems() {
		List<String> p = new ArrayList<>();
		if (auth.devLogin()) {
			p.add("APP_AUTH_DEV_LOGIN must be false (it lets anyone sign in as anyone)");
		}
		if (auth.jwtSecret() == null || auth.jwtSecret().isBlank()) {
			p.add("JWT_SECRET is required (openssl rand -base64 32)");
		}
		if (auth.frontendUrl() == null || !auth.frontendUrl().startsWith("https://")) {
			p.add("FRONTEND_URL must be an https:// URL");
		}
		if (auth.allowedOrigins() == null || auth.allowedOrigins().isEmpty()
				|| auth.allowedOrigins().stream().anyMatch(o -> !o.startsWith("https://") || o.contains("*"))) {
			p.add("CORS_ALLOWED_ORIGINS must list only exact https:// origins");
		}
		if (auth.google().configured() && (tokenKey == null || tokenKey.isBlank())) {
			p.add("TOKEN_ENCRYPTION_KEY is required when Google sign-in/Gmail is configured");
		}
		if (billing.enabled() && "staging".equals(appEnv) && billing.live()) {
			p.add("Staging must use Razorpay test keys (rzp_test_), never live ones");
		}
		if (billing.enabled() && (billing.webhookSecret() == null || billing.webhookSecret().length() < 12)) {
			p.add("RAZORPAY_WEBHOOK_SECRET is required with payments on (12+ characters)");
		}
		if (dbPassword == null || dbPassword.length() < 16 || "fresherpilot".equals(dbPassword)) {
			p.add("DB_PASSWORD must be a real secret (16+ characters, not the dev default)");
		}
		return p;
	}

}
