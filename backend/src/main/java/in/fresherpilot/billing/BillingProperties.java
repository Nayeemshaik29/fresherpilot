package in.fresherpilot.billing;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Pro is paid by UPI straight to the owner's business QR, and the owner approves each payment (Razorpay and Cashfree
 * refuse job-search businesses). Nothing here is secret: people pay to the UPI id.
 *
 * @param upiId the owner's business UPI id (VPA), e.g. noscambro@ybl. Empty = no payments: everything is free.
 * @param payeeName name shown in the payer's UPI app
 * @param adminEmails Google accounts allowed to approve payments
 * @param pricePaise ₹79 = 7900
 */
@ConfigurationProperties("app.billing")
public record BillingProperties(String upiId, String payeeName, List<String> adminEmails, int pricePaise, int passDays,
		int freeInterviewsPerMonth) {

	public BillingProperties {
		adminEmails = adminEmails == null ? List.of()
				: adminEmails.stream().map(e -> e.strip().toLowerCase(Locale.ROOT)).filter(e -> !e.isEmpty()).toList();
	}

	/** Without a UPI id there is nothing to buy, so every feature stays open (local dev, tests, the demo app). */
	public boolean enabled() {
		return upiId != null && upiId.strip().matches("[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9]{1,64}");
	}

	/** UPI payments are always real money. */
	public boolean live() {
		return enabled();
	}

	public boolean isAdmin(String email) {
		return email != null && adminEmails.contains(email.strip().toLowerCase(Locale.ROOT));
	}

}
