package in.fresherpilot.billing;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/billing")
class BillingController {

	private final BillingService billing;

	private final UserService users;

	BillingController(BillingService billing, UserService users) {
		this.billing = billing;
		this.users = users;
	}

	@GetMapping
	BillingService.Plan plan(@AuthenticationPrincipal Jwt jwt) {
		return billing.plan(userId(jwt));
	}

	@PostMapping("/checkout")
	BillingService.Checkout checkout(@AuthenticationPrincipal Jwt jwt) {
		return billing.checkout(userId(jwt));
	}

	/** utr: the UPI reference number. Optional: the pay screen no longer asks for it. */
	record Claim(@NotBlank @Pattern(regexp = "nsb_[a-f0-9]{24}") String orderId, @Pattern(regexp = "[0-9]{12}") String utr) {
	}

	@PostMapping("/claim")
	BillingService.Plan claim(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Claim c) {
		return billing.claim(userId(jwt), c.orderId(), c.utr());
	}

	/** Owner only (ADMIN_EMAILS); everyone else gets 404. */
	@GetMapping("/claims")
	List<BillingService.Claim> claims(@AuthenticationPrincipal Jwt jwt) {
		return billing.claims(email(jwt));
	}

	@PostMapping("/claims/{orderId}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void approve(@AuthenticationPrincipal Jwt jwt, @PathVariable @Pattern(regexp = "nsb_[a-f0-9]{24}") String orderId) {
		billing.approve(email(jwt), orderId);
	}

	@PostMapping("/claims/{orderId}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void reject(@AuthenticationPrincipal Jwt jwt, @PathVariable @Pattern(regexp = "nsb_[a-f0-9]{24}") String orderId) {
		billing.reject(email(jwt), orderId);
	}

	private String email(Jwt jwt) {
		return users.get(userId(jwt)).getEmail();
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
