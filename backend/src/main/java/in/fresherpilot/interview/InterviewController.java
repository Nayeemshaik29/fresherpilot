package in.fresherpilot.interview;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mock interviews. Only text reaches the server: speech is turned into text in the user's browser. */
@RestController
@RequestMapping("/api/interviews")
class InterviewController {

	record StartRequest(Long jobId) {
	}

	record AnswerRequest(@NotBlank @Size(max = 4000) String answer) {
	}

	private final InterviewService service;

	InterviewController(InterviewService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	InterviewService.Interview start(@AuthenticationPrincipal Jwt jwt, @RequestBody StartRequest req) {
		return service.start(userId(jwt), req.jobId());
	}

	@GetMapping
	List<InterviewService.Summary> list(@AuthenticationPrincipal Jwt jwt) {
		return service.list(userId(jwt));
	}

	@GetMapping("/{id}")
	InterviewService.Interview get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.get(userId(jwt), id);
	}

	@PutMapping("/{id}/answers/{position}")
	InterviewService.Question answer(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @PathVariable int position, @Valid @RequestBody AnswerRequest req) {
		return service.answer(userId(jwt), id, position, req.answer());
	}

	@PostMapping("/{id}/finish")
	InterviewService.Interview finish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return service.finish(userId(jwt), id);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		service.delete(userId(jwt), id);
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
