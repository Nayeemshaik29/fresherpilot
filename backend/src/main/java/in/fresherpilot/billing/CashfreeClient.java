package in.fresherpilot.billing;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/**
 * The Cashfree Payment Gateway calls we need (API version 2023-08-01), plus the webhook signature check. Server to
 * server only: the secret key never leaves here. Test keys (app id starting "TEST") use the sandbox.
 */
@Component
@EnableConfigurationProperties(BillingProperties.class)
public class CashfreeClient {

	static final String API_VERSION = "2023-08-01";

	/** What the browser needs to open Cashfree's checkout for this order. */
	public record Session(String orderId, String paymentSessionId) {
	}

	/** A successful payment on an order, as Cashfree reports it. Amount in paise. */
	public record Paid(String paymentId, int amountPaise, String currency) {
	}

	public record Customer(String id, String name, String email, String phone) {
	}

	private final RestClient http;

	CashfreeClient(BillingProperties props, RestClient.Builder builder) {
		this.http = builder.clone().baseUrl(props.live() ? "https://api.cashfree.com/pg" : "https://sandbox.cashfree.com/pg")
			.defaultHeaders(h -> {
				if (props.enabled()) {
					h.set("x-client-id", props.appId());
					h.set("x-client-secret", props.secretKey());
				}
				h.set("x-api-version", API_VERSION);
			})
			.defaultHeader(HttpHeaders.USER_AGENT, "NoScamBro/1.0").build();
	}

	/** returnUrl may contain {order_id}; notifyUrl must be https (it is left out otherwise). */
	public Session createOrder(String orderId, int amountPaise, Customer customer, String note, String returnUrl, String notifyUrl) {
		Map<String, Object> meta = new LinkedHashMap<>();
		meta.put("return_url", returnUrl);
		if (notifyUrl != null && notifyUrl.startsWith("https://")) {
			meta.put("notify_url", notifyUrl);
		}
		Map<String, Object> cust = new LinkedHashMap<>();
		cust.put("customer_id", customer.id());
		cust.put("customer_phone", customer.phone());
		cust.put("customer_email", customer.email());
		if (customer.name() != null && !customer.name().isBlank()) {
			cust.put("customer_name", customer.name());
		}
		JsonNode n = http.post().uri("/orders")
			.body(Map.of("order_id", orderId, "order_amount", BigDecimal.valueOf(amountPaise, 2), "order_currency", "INR",
					"customer_details", cust, "order_meta", meta, "order_note", note))
			.retrieve().body(JsonNode.class);
		return new Session(n.path("order_id").asString(), n.path("payment_session_id").asString());
	}

	/** The order's successful payment, if any. Only this, fetched from Cashfree, ever unlocks Pro. */
	public Optional<Paid> successfulPayment(String orderId) {
		JsonNode list = http.get().uri("/orders/{id}/payments", orderId).retrieve().body(JsonNode.class);
		if (list == null) {
			return Optional.empty();
		}
		for (JsonNode p : list) {
			if ("SUCCESS".equals(p.path("payment_status").asString())) {
				return Optional.of(new Paid(p.path("cf_payment_id").asString(), paise(p.path("payment_amount")), p.path("payment_currency").asString("INR")));
			}
		}
		return Optional.empty();
	}

	static int paise(JsonNode rupees) {
		return rupees.decimalValue().movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).intValueExact();
	}

	/** Cashfree signs webhooks as base64(HMAC-SHA256(timestamp + raw body)) with the secret key. */
	public static boolean validWebhook(String timestamp, String body, String signature, String secret) {
		if (timestamp == null || signature == null || secret == null || secret.isBlank()) {
			return false;
		}
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] expected = Base64.getEncoder().encode(mac.doFinal((timestamp + body).getBytes(StandardCharsets.UTF_8)));
			return MessageDigest.isEqual(expected, signature.strip().getBytes(StandardCharsets.UTF_8));
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

}
