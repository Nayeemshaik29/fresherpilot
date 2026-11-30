package in.fresherpilot.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import in.fresherpilot.user.AppUser;
import in.fresherpilot.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/auth")
class AuthController {

	private final AuthProperties props;

	private final UserService users;

	private final JwtService jwt;

	AuthController(AuthProperties props, UserService users, JwtService jwt) {
		this.props = props;
		this.users = users;
		this.jwt = jwt;
	}

	/** Tells the PWA which sign-in buttons to show. */
	@GetMapping("/providers")
	Providers providers() {
		return new Providers(props.google().configured(), props.devLogin());
	}

	/** Local development and e2e only. Disabled unless APP_AUTH_DEV_LOGIN=true (never set it in prod). */
	@PostMapping("/dev-login")
	TokenResponse devLogin(@Valid @RequestBody DevLoginRequest req) {
		if (!props.devLogin()) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		}
		AppUser user = users.upsertFromLogin("dev:" + req.email(), req.email(), req.name(), null);
		if (Boolean.TRUE.equals(req.acceptPrivacy())) {
			users.acceptPrivacy(user.getId(), UserGate.PRIVACY_VERSION);
		}
		return new TokenResponse(jwt.issue(user));
	}

	record Providers(boolean google, boolean devLogin) {
	}

	/** acceptPrivacy: test/e2e convenience (this endpoint only exists with APP_AUTH_DEV_LOGIN=true). */
	record DevLoginRequest(@NotBlank @Email @Size(max = 320) String email, @NotBlank @Size(max = 200) String name,
			Boolean acceptPrivacy) {
	}

	record TokenResponse(String token) {
	}

}
