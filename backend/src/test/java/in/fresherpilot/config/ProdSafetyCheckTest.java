package in.fresherpilot.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.billing.BillingProperties;

class ProdSafetyCheckTest {

	private static AuthProperties auth(boolean devLogin, String secret, String frontend, List<String> origins, String googleId) {
		return new AuthProperties(secret, Duration.ofDays(7), frontend, origins, devLogin, new AuthProperties.Google(googleId, googleId));
	}

	@Test
	void safeConfigStarts() {
		var ok = new ProdSafetyCheck(auth(false, "c2VjcmV0", "https://noscambro.pages.dev", List.of("https://noscambro.pages.dev"), "cid"),
				"a2V5", "a-long-random-db-password", new BillingProperties("noscambro@ybl", "NoScamBro", java.util.List.of("owner@example.com"), 7900, 30, 3), "production");
		assertThat(ok.problems()).isEmpty();
		ok.afterSingletonsInstantiated();
	}

	@Test
	void everyUnsafeSettingIsReported() {
		var bad = new ProdSafetyCheck(auth(true, "", "http://localhost:5173", List.of("http://localhost:5173", "*"), "cid"), "", "fresherpilot", new BillingProperties("noscambro@ybl", "NoScamBro", java.util.List.of(), 7900, 30, 3), "staging");
		assertThat(bad.problems()).hasSize(8)
			.anyMatch(s -> s.contains("APP_AUTH_DEV_LOGIN")).anyMatch(s -> s.contains("JWT_SECRET"))
			.anyMatch(s -> s.contains("FRONTEND_URL")).anyMatch(s -> s.contains("CORS_ALLOWED_ORIGINS"))
			.anyMatch(s -> s.contains("TOKEN_ENCRYPTION_KEY")).anyMatch(s -> s.contains("DB_PASSWORD")).anyMatch(s -> s.contains("Staging must not take real UPI")).anyMatch(s -> s.contains("ADMIN_EMAILS"));
		assertThatThrownBy(bad::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Unsafe production configuration");
	}

}
