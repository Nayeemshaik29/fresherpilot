package in.fresherpilot.notify;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.auth.AuthProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/notifications")
class NotificationController {

	private final NotificationService notifications;

	private final DigestService digests;

	private final AuthProperties auth;

	NotificationController(NotificationService notifications, DigestService digests, AuthProperties auth) {
		this.notifications = notifications;
		this.digests = digests;
		this.auth = auth;
	}

	@GetMapping("/settings")
	NotificationService.Settings settings(@AuthenticationPrincipal Jwt jwt) {
		return notifications.settings(userId(jwt));
	}

	record SettingsRequest(Boolean digestPush, Boolean digestEmail, @Min(0) @Max(23) Integer digestHour) {
	}

	@PutMapping("/settings")
	NotificationService.Settings update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SettingsRequest req) {
		return notifications.update(userId(jwt), req.digestPush(), req.digestEmail(), req.digestHour());
	}

	/** Shape of the browser's PushSubscription.toJSON(). */
	record SubscriptionRequest(@NotBlank @Size(max = 1000) String endpoint, @NotNull @Valid Keys keys) {

		record Keys(@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {
		}

	}

	@PostMapping("/subscriptions")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void subscribe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SubscriptionRequest req) {
		notifications.subscribe(userId(jwt), req.endpoint(), req.keys().p256dh(), req.keys().auth());
	}

	record EndpointRequest(@NotBlank @Size(max = 1000) String endpoint) {
	}

	@DeleteMapping("/subscriptions")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void unsubscribe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EndpointRequest req) {
		notifications.unsubscribe(userId(jwt), req.endpoint());
	}

	/** "Send me a test notification" button. */
	@PostMapping("/test")
	Map<String, Integer> test(@AuthenticationPrincipal Jwt jwt) {
		int sent = notifications.pushToUser(userId(jwt),
				"{\"title\":\"FresherPilot\",\"body\":\"Notifications are working. See you tomorrow morning!\",\"url\":\"/\",\"tag\":\"test\"}");
		return Map.of("sent", sent);
	}

	/** Preview what today's digest would say (also used by the Home screen). */
	@GetMapping("/digest/preview")
	DigestService.Digest preview(@AuthenticationPrincipal Jwt jwt) {
		return digests.build(userId(jwt));
	}

	/** Email unsubscribe link (GET from the email, POST from Gmail's one-click button). Public; HMAC-signed. */
	@GetMapping("/unsubscribe")
	void unsubscribeLink(@RequestParam String u, @RequestParam String sig, HttpServletResponse res) throws IOException {
		boolean ok = notifications.unsubscribeEmail(u, sig);
		res.sendRedirect(auth.frontendUrl() + "/profile?unsubscribed=" + (ok ? "1" : "0"));
	}

	@PostMapping("/unsubscribe")
	@ResponseStatus(HttpStatus.OK)
	void unsubscribeOneClick(@RequestParam String u, @RequestParam String sig) {
		notifications.unsubscribeEmail(u, sig);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
