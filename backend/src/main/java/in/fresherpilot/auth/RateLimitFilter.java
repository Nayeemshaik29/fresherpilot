package in.fresherpilot.auth;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

/**
 * Per-IP and per-user rate limits (Bucket4j token buckets, in memory: one backend instance on the free VM), a JSON
 * body size cap, and the DPDP consent gate. Runs after JWT authentication so it knows the user.
 */
class RateLimitFilter extends OncePerRequestFilter {

	/** JSON bodies are small in this API; multipart uploads have their own 2 MB limit. */
	static final long MAX_JSON_BYTES = 256 * 1024;

	record Rule(String name, String method, Pattern path, int capacity, Duration period, boolean perIp) {
	}

	/** Stricter limits for expensive or abusable endpoints. Checked in order; all matching rules apply. */
	static final List<Rule> RULES = List.of(
			new Rule("dev-login", "POST", Pattern.compile("^/api/auth/dev-login$"), 10, Duration.ofMinutes(1), true),
			new Rule("public-callback", "GET", Pattern.compile("^/api/(gmail/oauth/callback|notifications/unsubscribe)$"), 30, Duration.ofMinutes(1), true),
			new Rule("resume", "POST", Pattern.compile("^/api/profile/resume$"), 10, Duration.ofHours(1), false),
			new Rule("paste-check", "POST", Pattern.compile("^/api/inbox/check$"), 30, Duration.ofHours(1), false),
			new Rule("draft", "POST", Pattern.compile("^/api/inbox/\\d+/draft$"), 30, Duration.ofHours(1), false),
			new Rule("send", "POST", Pattern.compile("^/api/inbox/\\d+/send$"), 20, Duration.ofHours(1), false),
			new Rule("sync", "POST", Pattern.compile("^/api/(inbox/sync|jobs/refresh)$"), 20, Duration.ofHours(1), false),
			new Rule("gmail-connect", "POST", Pattern.compile("^/api/gmail/connect$"), 10, Duration.ofHours(1), false),
			new Rule("push-test", "POST", Pattern.compile("^/api/notifications/test$"), 10, Duration.ofHours(1), false),
			new Rule("extension-token", "POST", Pattern.compile("^/api/me/extension-token$"), 10, Duration.ofHours(1), false),
			new Rule("extension-autofill", "GET", Pattern.compile("^/api/extension/autofill$"), 120, Duration.ofHours(1), false),
			new Rule("extension-save", "POST", Pattern.compile("^/api/extension/applications$"), 60, Duration.ofHours(1), false),
			new Rule("interview-start", "POST", Pattern.compile("^/api/interviews$"), 10, Duration.ofHours(1), false),
			new Rule("interview-finish", "POST", Pattern.compile("^/api/interviews/\\d+/finish$"), 10, Duration.ofHours(1), false),
			new Rule("billing-checkout", "POST", Pattern.compile("^/api/billing/(checkout|claim)$"), 20, Duration.ofHours(1), false),
			new Rule("admin", "GET", Pattern.compile("^/api/admin/.*$"), 120, Duration.ofHours(1), false),
			new Rule("export", "GET", Pattern.compile("^/api/me/export$"), 5, Duration.ofHours(1), false));

	/** Paths usable before accepting the privacy notice. */
	private static final Pattern CONSENT_FREE = Pattern.compile(
			"^/api/(health|auth/.*|me|me/consent|me/export|gmail/oauth/callback|notifications/unsubscribe)$");

	private record Entry(Bucket bucket, long lastUsedNanos) {
	}

	private final Map<String, Entry> buckets = new ConcurrentHashMap<>();

	private final UserGate gate;

	private final in.fresherpilot.admin.UsageTracker usage;

	private final int perUserPerMinute;

	private final int perIpPerMinute;

	/** Header that carries the visitor's address, set by the host's edge (blank = use the socket address). */
	private final String clientIpHeader;

	/** Temporary: log the proxy headers of health checks, to learn what the host sends. Off by default. */
	private final boolean debugIp;

	private final java.util.concurrent.atomic.AtomicInteger debugLines = new java.util.concurrent.atomic.AtomicInteger();

	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(RateLimitFilter.class);

	RateLimitFilter(UserGate gate, in.fresherpilot.admin.UsageTracker usage, int perUserPerMinute, int perIpPerMinute,
			String clientIpHeader, boolean debugIp) {
		this.clientIpHeader = clientIpHeader == null ? "" : clientIpHeader.trim();
		this.debugIp = debugIp;
		this.gate = gate;
		this.usage = usage;
		this.perUserPerMinute = perUserPerMinute;
		this.perIpPerMinute = perIpPerMinute;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith("/api/") || "OPTIONS".equals(request.getMethod());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
			throws ServletException, IOException {
		String contentType = req.getContentType() == null ? "" : req.getContentType();
		if (!contentType.startsWith(MediaType.MULTIPART_FORM_DATA_VALUE) && req.getContentLengthLong() > MAX_JSON_BYTES) {
			problem(res, 413, "payload_too_large", "The request is too large.", 0);
			return;
		}
		String ip = clientIp(req, clientIpHeader);
		if (debugIp && "/api/health".equals(req.getRequestURI()) && debugLines.incrementAndGet() <= 20) {
			LOG.info("client-ip debug: remote={} xff={} cf={} tci={} xri={}", req.getRemoteAddr(), req.getHeader("X-Forwarded-For"),
					req.getHeader("CF-Connecting-IP"), req.getHeader("True-Client-IP"), req.getHeader("X-Real-IP"));
		}
		UUID userId = currentUser();
		String path = req.getRequestURI();

		if (!consume("ip:" + ip, perIpPerMinute * (userId == null ? 1 : 2), Duration.ofMinutes(1), res)) {
			return;
		}
		if (userId != null && !consume("user:" + userId, perUserPerMinute, Duration.ofMinutes(1), res)) {
			return;
		}
		for (Rule r : RULES) {
			if (r.method().equals(req.getMethod()) && r.path().matcher(path).matches()) {
				String who = r.perIp() || userId == null ? "ip:" + ip : "user:" + userId;
				if (!consume(r.name() + ":" + who, r.capacity(), r.period(), res)) {
					return;
				}
			}
		}
		if (userId != null && !CONSENT_FREE.matcher(path).matches() && !("DELETE".equals(req.getMethod()) && "/api/me".equals(path))
				&& !gate.hasConsented(userId)) {
			problem(res, 403, "privacy_consent_required", "Please review and accept the privacy notice to continue.", 0);
			return;
		}
		if (userId != null && !"/api/health".equals(path) && gate.hasConsented(userId)) {
			usage.touch(userId);
		}
		chain.doFilter(req, res);
	}

	private static final Pattern IP_LITERAL = Pattern.compile("^([0-9]{1,3}(\\.[0-9]{1,3}){3}|[0-9a-fA-F:]{2,45})$");

	/**
	 * The address to rate-limit. With a configured header (e.g. CF-Connecting-IP, which the host's edge overwrites on
	 * every request) its first value is used if it is a plain IP address; anything else, or no header, falls back to
	 * the socket address. A garbage value can therefore never create a new bucket key.
	 */
	static String clientIp(HttpServletRequest req, String header) {
		if (header != null && !header.isBlank()) {
			String v = req.getHeader(header);
			if (v != null) {
				String first = v.split(",")[0].trim();
				if (IP_LITERAL.matcher(first).matches()) {
					return first;
				}
			}
		}
		return req.getRemoteAddr();
	}

	private boolean consume(String key, int capacity, Duration period, HttpServletResponse res) throws IOException {
		Entry e = buckets.compute(key, (k, old) -> new Entry(old != null ? old.bucket()
				: Bucket.builder().addLimit(Bandwidth.builder().capacity(capacity).refillGreedy(capacity, period).build()).build(),
				System.nanoTime()));
		ConsumptionProbe probe = e.bucket().tryConsumeAndReturnRemaining(1);
		if (probe.isConsumed()) {
			if (buckets.size() > 100_000) {
				evictIdle();
			}
			return true;
		}
		long wait = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
		problem(res, 429, "rate_limited", "Too many requests. Please wait a moment and try again.", wait);
		return false;
	}

	/** Drops buckets idle for over 2 hours (all limits refill fully within that time). */
	void evictIdle() {
		long cutoff = System.nanoTime() - Duration.ofHours(2).toNanos();
		buckets.entrySet().removeIf(e -> e.getValue().lastUsedNanos() < cutoff);
	}

	private static UUID currentUser() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth instanceof JwtAuthenticationToken jwt) {
			try {
				return UUID.fromString(jwt.getToken().getSubject());
			}
			catch (IllegalArgumentException e) {
				return null;
			}
		}
		return null;
	}

	private static void problem(HttpServletResponse res, int status, String code, String detail, long retryAfter) throws IOException {
		res.setStatus(status);
		res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		if (retryAfter > 0) {
			res.setHeader("Retry-After", String.valueOf(retryAfter));
		}
		res.getWriter().write("{\"status\":" + status + ",\"code\":\"" + code + "\",\"detail\":\"" + detail + "\"}");
	}

}
