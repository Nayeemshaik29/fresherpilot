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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import in.fresherpilot.common.BadRequestException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import tools.jackson.core.JacksonException;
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

	/** Cashfree needs a mobile number on every order. */
	record StartCheckout(@NotBlank @Pattern(regexp = "[6-9][0-9]{9}") String phone) {
	}

	@PostMapping("/checkout")
	BillingService.Checkout checkout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody StartCheckout c) {
		String notify = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/billing/webhook").toUriString();
		return billing.checkout(userId(jwt), c.phone(), notify);
	}

	record Confirm(@NotBlank @Pattern(regexp = "nsb_[a-f0-9]{24}") String orderId) {
	}

	@PostMapping("/confirm")
	BillingService.Plan confirm(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Confirm c) {
		return billing.confirm(userId(jwt), c.orderId());
	}

	/** Called by Cashfree, not the app. Public, but only a correctly signed body makes us check the order with Cashfree. */
	@PostMapping("/webhook")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void webhook(@RequestBody String body, @RequestHeader(name = "x-webhook-timestamp", required = false) String timestamp,
			@RequestHeader(name = "x-webhook-signature", required = false) String signature) {
		String orderId;
		try {
			orderId = json.readTree(body).path("data").path("order").path("order_id").asString(null);
		}
		catch (JacksonException e) {
			throw new BadRequestException("bad_request", "Not JSON.");
		}
		billing.webhook(body, timestamp, signature, orderId);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
