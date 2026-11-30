package in.fresherpilot.tracker;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.tracker.TrackerService.Application;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/applications")
class TrackerController {

	private final TrackerService tracker;

	TrackerController(TrackerService tracker) {
		this.tracker = tracker;
	}

	@GetMapping
	List<Application> list(@AuthenticationPrincipal Jwt jwt) {
		return tracker.list(userId(jwt));
	}

	/** Either {jobId} (from the job feed) or {company, role} for a job found elsewhere. */
	record CreateRequest(Long jobId, @Size(max = 200) String company, @Size(max = 200) String role,
			@Size(max = 1000) String applyUrl, Stage stage, @Size(max = 2000) String notes) {
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	Application create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRequest req) {
		return tracker.create(userId(jwt), req.jobId(), req.company(), req.role(), req.applyUrl(),
				req.stage() == null ? Stage.APPLIED : req.stage(), req.notes());
	}

	record UpdateRequest(Stage stage, @Size(max = 2000) String notes) {
	}

	@PatchMapping("/{id}")
	Application update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody UpdateRequest req) {
		return tracker.update(userId(jwt), id, req.stage(), req.notes());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		tracker.delete(userId(jwt), id);
	}

	@GetMapping("/{id}/events")
	List<TrackerService.Event> events(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return tracker.events(userId(jwt), id);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
