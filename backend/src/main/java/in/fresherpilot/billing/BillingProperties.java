package in.fresherpilot.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cashfree Payment Gateway keys (Cashfree dashboard → Developers → API keys). Only two values: Cashfree signs webhooks
 * with the same secret key, so there is no separate webhook secret.
 *
 * @param appId "TEST…" for the sandbox, otherwise production (real money)
 * @param pricePaise ₹79 = 7900
 */
@ConfigurationProperties("app.billing")
public record BillingProperties(String appId, String secretKey, int pricePaise, int passDays, int freeInterviewsPerMonth) {

	/** Without keys there is nothing to buy, so every feature stays open (local dev, tests, the demo app). */
	public boolean enabled() {
		return appId != null && !appId.isBlank() && secretKey != null && !secretKey.isBlank();
	}

	public boolean live() {
		return enabled() && !appId.strip().toUpperCase().startsWith("TEST");
	}

}
