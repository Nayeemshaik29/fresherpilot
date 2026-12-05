package in.fresherpilot.billing;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.common.BadRequestException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/billing")
class BillingController {

	private final BillingService billing;

	private final JsonMapper json;

	BillingController(BillingService billing, JsonMapper json) {
		this.billing = billing;
		this.json = json;
	}

	@GetMapping
	BillingService.Plan plan(@AuthenticationPrincipal Jwt jwt) {
		return billing.plan(userId(jwt));
	}

	@PostMapping("/checkout")
	BillingService.Checkout checkout(@AuthenticationPrincipal Jwt jwt) {
		return billing.checkout(userId(jwt));
	}

	record Confirm(@NotBlank @Pattern(regexp = "order_[A-Za-z0-9]{6,40}") String orderId, @NotBlank @Pattern(regexp = "pay_[A-Za-z0-9]{6,40}") String paymentId,
			@NotBlank @Pattern(regexp = "[a-f0-9]{64}") String signature) {
	}

	@PostMapping("/confirm")
	BillingService.Plan confirm(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Confirm c) {
		return billing.confirm(userId(jwt), c.orderId(), c.paymentId(), c.signature());
	}

	/** Called by Razorpay, not the app. Public, but only a correctly signed body changes anything. */
	@PostMapping("/webhook")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void webhook(@RequestBody String body, @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature) {
		JsonNode p;
		try {
			p = json.readTree(body).path("payload").path("payment").path("entity");
		}
		catch (JacksonException e) {
			throw new BadRequestException("bad_request", "Not JSON.");
		}
		billing.webhook(body, signature, p.isMissingNode() ? null
				: new RazorpayClient.Payment(p.path("id").asString(), p.path("order_id").asString(null), p.path("amount").asInt(), p.path("currency").asString(), p.path("status").asString()));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
