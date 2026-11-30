package in.fresherpilot.privacy;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.user.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/me")
class PrivacyController {

	private final PrivacyService privacy;

	private final UserService users;

	PrivacyController(PrivacyService privacy, UserService users) {
		this.privacy = privacy;
		this.users = users;
	}

	record ConsentRequest(@NotBlank String version, @NotNull Boolean adult) {
	}

	@PostMapping("/consent")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void consent(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ConsentRequest req) {
		privacy.accept(userId(jwt), req.version(), req.adult());
	}

	/** "Download my data": a JSON file of everything we store about you. */
	@GetMapping("/export")
	ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal Jwt jwt) {
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fresherpilot-data-" + LocalDate.now() + ".json\"")
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.contentType(MediaType.APPLICATION_JSON)
			.body(privacy.export(userId(jwt)));
	}

	/** Every existing token (other phones/browsers too) stops working. */
	@PostMapping("/sign-out-everywhere")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void signOutEverywhere(@AuthenticationPrincipal Jwt jwt) {
		users.revokeTokens(userId(jwt));
	}

	record DeleteRequest(String confirm) {
	}

	/** Permanent. The client must send {"confirm":"DELETE"}. */
	@DeleteMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @RequestBody(required = false) DeleteRequest req) {
		if (req == null || !"DELETE".equals(req.confirm())) {
			throw new BadRequestException("confirm_required", "Type DELETE to confirm.");
		}
		privacy.delete(userId(jwt));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
