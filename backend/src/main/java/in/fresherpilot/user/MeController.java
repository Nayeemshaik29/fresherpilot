package in.fresherpilot.user;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.profile.ProfileService;

@RestController
@RequestMapping("/api/me")
class MeController {

	private final UserService users;

	private final ProfileService profiles;

	MeController(UserService users, ProfileService profiles) {
		this.users = users;
		this.profiles = profiles;
	}

	@GetMapping
	Me me(@AuthenticationPrincipal Jwt jwt) {
		UUID id = UUID.fromString(jwt.getSubject());
		AppUser u = users.get(id);
		boolean consentRequired = !in.fresherpilot.auth.UserGate.PRIVACY_VERSION.equals(users.privacyVersion(id));
		return new Me(u.getId(), u.getEmail(), u.getName(), u.getAvatarUrl(), u.getAiConsentAt() != null,
				profiles.status(id), consentRequired, in.fresherpilot.auth.UserGate.PRIVACY_VERSION);
	}

	/**
	 * profileStatus: NONE (no resume yet), DRAFT (parsed, not confirmed), CONFIRMED. consentRequired: the user must
	 * accept privacyVersion before anything else works (DPDP).
	 */
	record Me(UUID id, String email, String name, String avatarUrl, boolean aiConsent, String profileStatus,
			boolean consentRequired, String privacyVersion) {
	}

}
