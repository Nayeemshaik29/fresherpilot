package in.fresherpilot.extension;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.billing.BillingService;
import in.fresherpilot.auth.JwtService;
import in.fresherpilot.extension.AutofillService.Autofill;
import in.fresherpilot.tracker.TrackerService;
import in.fresherpilot.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Chrome extension API. The PWA mints the token; everything under /api/extension accepts only that token, and that
 * token works nowhere else (see SecurityConfig).
 */
@RestController
class ExtensionController {

	private final JwtService jwtService;

	private final UserService users;

	private final AutofillService autofill;

	private final TrackerService tracker;

	private final AuditService audit;

	private final BillingService billing;

	ExtensionController(JwtService jwtService, UserService users, AutofillService autofill, TrackerService tracker, AuditService audit, BillingService billing) {
		this.jwtService = jwtService;
		this.users = users;
		this.autofill = autofill;
		this.tracker = tracker;
		this.audit = audit;
		this.billing = billing;
	}

	record TokenResponse(String token) {
	}

	/** Called by the signed-in PWA after the user taps "Connect". */
	@PostMapping("/api/me/extension-token")
	TokenResponse connect(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = userId(jwt);
		billing.require(userId, BillingService.Feature.EXTENSION);
		audit.record(userId, "EXTENSION_CONNECTED", null);
		return new TokenResponse(jwtService.issueForExtension(users.get(userId)));
	}

	/** The fields needed to fill an application form. Read only when the user clicks the extension. */
	@GetMapping("/api/extension/autofill")
	Autofill autofill(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = userId(jwt);
		audit.record(userId, "EXTENSION_PROFILE_READ", null);
		return autofill.get(userId);
	}

	record SaveJobRequest(@NotBlank @Size(max = 200) String company, @NotBlank @Size(max = 200) String role,
			@NotBlank @Size(max = 1000) @Pattern(regexp = "^https?://\\S+$") String url, @NotNull Boolean applied) {
	}

	record SavedJob(long id, String stage) {
	}

	/** Puts the job page the user is looking at on their application board. Saving the same page twice is a no-op. */
	@PostMapping("/api/extension/applications")
	@ResponseStatus(HttpStatus.CREATED)
	SavedJob saveJob(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SaveJobRequest req) {
		var a = tracker.saveFromPage(userId(jwt), req.company(), req.role(), req.url(), req.applied());
		return new SavedJob(a.id(), a.stage().name());
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
