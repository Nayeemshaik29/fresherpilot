package in.fresherpilot.health;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lightweight public health check for the PWA and uptime monitors. */
@RestController
@RequestMapping("/api")
class HealthController {

	private final String version;

	HealthController(@Value("${app.version}") String version) {
		this.version = version;
	}

	@GetMapping("/health")
	HealthResponse health() {
		return new HealthResponse("UP", version, Instant.now());
	}

	record HealthResponse(String status, String version, Instant time) {
	}

}
