package in.fresherpilot.admin;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.user.UserService;

/** Owner only (ADMIN_EMAILS); everyone else gets 404, so the page does not reveal that it exists. */
@RestController
@RequestMapping("/api/admin")
class AdminController {

	private final AdminService admin;

	private final UserService users;

	AdminController(AdminService admin, UserService users) {
		this.admin = admin;
		this.users = users;
	}

	@GetMapping("/overview")
	AdminService.Overview overview(@AuthenticationPrincipal Jwt jwt) {
		return admin.overview(email(jwt));
	}

	@GetMapping("/users")
	List<AdminService.UserRow> users(@AuthenticationPrincipal Jwt jwt) {
		return admin.users(email(jwt));
	}

	@GetMapping("/users/{id}")
	AdminService.UserDetail user(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return admin.user(email(jwt), id);
	}

	private String email(Jwt jwt) {
		return users.get(UUID.fromString(jwt.getSubject())).getEmail();
	}

}
