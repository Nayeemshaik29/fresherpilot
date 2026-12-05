package in.fresherpilot.billing;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param keyId Razorpay key id: rzp_test_… for testing, rzp_live_… for real money
 * @param webhookSecret the secret typed when creating the webhook in the Razorpay dashboard
 * @param pricePaise ₹79 = 7900
 */
@ConfigurationProperties("app.billing")
public record BillingProperties(String keyId, String keySecret, String webhookSecret, int pricePaise, int passDays, int freeInterviewsPerMonth) {

	/** Without keys there is nothing to buy, so every feature stays open (local dev, tests, the demo app). */
	public boolean enabled() {
		return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
	}

	public boolean live() {
		return enabled() && keyId.startsWith("rzp_live_");
	}

}
