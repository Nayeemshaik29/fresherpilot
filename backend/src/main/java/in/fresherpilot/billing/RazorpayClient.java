package in.fresherpilot.billing;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** The two Razorpay API calls we need, plus signature checks. Server to server only: the secret never leaves here. */
@Component
@EnableConfigurationProperties(BillingProperties.class)
public class RazorpayClient {

	public record Order(String id, int amount, String currency) {
	}

	public record Payment(String id, String orderId, int amount, String currency, String status) {
	}

	private final RestClient http;

	RazorpayClient(BillingProperties props, RestClient.Builder builder) {
		this.http = builder.clone().baseUrl("https://api.razorpay.com/v1")
			.defaultHeaders(h -> {
				if (props.enabled()) {
					h.setBasicAuth(props.keyId(), props.keySecret());
				}
			})
			.defaultHeader(HttpHeaders.USER_AGENT, "NoScamBro/1.0").build();
	}

	public Order createOrder(int amountPaise, String receipt, Map<String, String> notes) {
		JsonNode n = http.post().uri("/orders").body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt, "notes", notes))
			.retrieve().body(JsonNode.class);
		return new Order(n.path("id").asString(), n.path("amount").asInt(), n.path("currency").asString());
	}

	public Payment payment(String paymentId) {
		JsonNode n = http.get().uri("/payments/{id}", paymentId).retrieve().body(JsonNode.class);
		return new Payment(n.path("id").asString(), n.path("order_id").asString(), n.path("amount").asInt(), n.path("currency").asString(),
				n.path("status").asString());
	}

	/** Razorpay signs checkout results as HMAC-SHA256(order_id + "|" + payment_id) and webhooks as HMAC-SHA256(raw body). */
	public static boolean validSignature(String data, String signature, String secret) {
		if (signature == null || secret == null || secret.isBlank()) {
			return false;
		}
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] expected = HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8))).getBytes(StandardCharsets.UTF_8);
			return MessageDigest.isEqual(expected, signature.strip().toLowerCase().getBytes(StandardCharsets.UTF_8));
		}
		catch (java.security.GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

}
