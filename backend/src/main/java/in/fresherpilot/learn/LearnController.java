package in.fresherpilot.learn;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.learn.LearnService.Progress;
import in.fresherpilot.learn.SkillGapService.Report;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api")
class LearnController {

	private final LearnService learn;

	private final SkillGapService gaps;

	LearnController(LearnService learn, SkillGapService gaps) {
		this.learn = learn;
		this.gaps = gaps;
	}

	@GetMapping("/learn/progress")
	Progress progress(@AuthenticationPrincipal Jwt jwt) {
		return learn.progress(userId(jwt));
	}

	@PostMapping("/learn/roadmaps/{roadmapId}/start")
	Progress start(@AuthenticationPrincipal Jwt jwt, @PathVariable String roadmapId) {
		return learn.start(userId(jwt), roadmapId);
	}

	record StepRequest(@NotNull Boolean done) {
	}

	@PutMapping("/learn/roadmaps/{roadmapId}/steps/{stepId}")
	Progress step(@AuthenticationPrincipal Jwt jwt, @PathVariable String roadmapId, @PathVariable String stepId,
			@Valid @RequestBody StepRequest req) {
		return learn.setStep(userId(jwt), roadmapId, stepId, req.done());
	}

	@GetMapping("/skills/gaps")
	Report skillGaps(@AuthenticationPrincipal Jwt jwt) {
		return gaps.report(userId(jwt));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
