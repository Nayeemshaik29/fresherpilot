package in.fresherpilot.companies;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Daily openings from company career portals, published hiring mailboxes and referral help. */
@RestController
@RequestMapping("/api/companies")
class CompanyController {

	private final CompanyService service;

	CompanyController(CompanyService service) {
		this.service = service;
	}

	@GetMapping
	CompanyService.Overview overview() {
		return service.overview();
	}

	@GetMapping("/{id}")
	CompanyService.Detail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return service.detail(UUID.fromString(jwt.getSubject()), id);
	}

}
