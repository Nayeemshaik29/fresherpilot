package in.fresherpilot.jobs;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.profile.CityCatalog;
import in.fresherpilot.profile.ProfileData;
import in.fresherpilot.profile.ProfileService;
import in.fresherpilot.queue.TaskQueue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@RestController
@RequestMapping("/api/jobs")
@EnableConfigurationProperties(JobsProperties.class)
class JobController {

	private static final Set<String> FILTERS = Set.of("all", "saved", "remote", "cities");

	private static final String CARD_COLUMNS = """
			j.id, j.title, j.company, j.location, j.remote, j.apply_url, j.source, j.salary, j.posted_at, j.fresher_friendly,
			m.score, m.matched_skills, m.missing_skills, coalesce(m.ai_reason, m.reason) AS reason, m.status
			""";

	private final JdbcClient jdbc;

	private final ProfileService profiles;

	private final TaskQueue queue;

	private final AuditService audit;

	private final org.springframework.context.ApplicationEventPublisher events;

	JobController(JdbcClient jdbc, ProfileService profiles, TaskQueue queue, AuditService audit,
			org.springframework.context.ApplicationEventPublisher events) {
		this.jdbc = jdbc;
		this.profiles = profiles;
		this.queue = queue;
		this.audit = audit;
		this.events = events;
	}

	/** state: NO_PROFILE (save a profile first), MATCHING (task running), READY. */
	record Feed(String state, List<JobCard> items, boolean hasMore, Instant matchedAt) {
	}

	record JobCard(long id, String title, String company, String location, boolean remote, String applyUrl,
			String source, String sourceLabel, String salary, Instant postedAt, boolean fresherFriendly, int score,
			List<String> matchedSkills, List<String> missingSkills, String reason, String status) {
	}

	record JobDetail(JobCard job, String description) {
	}

	record StatusRequest(@NotNull @Pattern(regexp = "NEW|SAVED|HIDDEN") String status) {
	}

	@GetMapping("/feed")
	Feed feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "all") String filter,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		UUID userId = userId(jwt);
		if (!FILTERS.contains(filter) || page < 0 || size < 1 || size > 50) {
			throw new BadRequestException("bad_filter", "Unknown filter or page size.");
		}
		var profile = profiles.findConfirmed(userId);
		if (profile.isEmpty()) {
			return new Feed("NO_PROFILE", List.of(), false, null);
		}
		StringBuilder sql = new StringBuilder("SELECT " + CARD_COLUMNS + " FROM job_matches m JOIN jobs j ON j.id = m.job_id WHERE m.user_id = ?");
		List<Object> params = new ArrayList<>(List.of(userId));
		switch (filter) {
			case "saved" -> sql.append(" AND m.status = 'SAVED'");
			case "remote" -> sql.append(" AND m.status <> 'HIDDEN' AND j.remote");
			case "cities" -> {
				sql.append(" AND m.status <> 'HIDDEN' AND EXISTS (SELECT 1 FROM unnest(?::text[]) c WHERE j.location ILIKE '%' || c || '%')");
				params.add(citySpellings(profile.get()));
			}
			default -> sql.append(" AND m.status <> 'HIDDEN'");
		}
		sql.append(" ORDER BY m.score DESC, j.posted_at DESC NULLS LAST, j.id LIMIT ? OFFSET ?");
		params.add(size + 1);
		params.add(page * size);
		List<JobCard> rows = jdbc.sql(sql.toString()).params(params).query((rs, n) -> card(rs)).list();
		boolean hasMore = rows.size() > size;
		List<JobCard> items = hasMore ? rows.subList(0, size) : rows;
		boolean matching = queue.isActive("match:" + userId);
		Instant matchedAt = jdbc.sql("SELECT max(matched_at) FROM job_matches WHERE user_id = ?").param(userId)
			.query(java.sql.Timestamp.class).optional().map(java.sql.Timestamp::toInstant).orElse(null);
		return new Feed(matching ? "MATCHING" : "READY", items, hasMore, matchedAt);
	}

	@GetMapping("/{id}")
	JobDetail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return jdbc.sql("SELECT " + CARD_COLUMNS + ", j.description FROM job_matches m JOIN jobs j ON j.id = m.job_id WHERE m.user_id = ? AND j.id = ?")
			.params(userId(jwt), id)
			.query((rs, n) -> new JobDetail(card(rs), rs.getString("description")))
			.optional()
			.orElseThrow(() -> new NotFoundException("Job not found."));
	}

	/** Save / hide / un-save a matched job. */
	@PutMapping("/{id}/status")
	JobCard setStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody StatusRequest req) {
		UUID userId = userId(jwt);
		int n = jdbc.sql("UPDATE job_matches SET status = ? WHERE user_id = ? AND job_id = ?").params(req.status(), userId, id).update();
		if (n == 0) {
			throw new NotFoundException("Job not found.");
		}
		audit.record(userId, "JOB_" + req.status(), "job " + id);
		events.publishEvent(new JobStatusChangedEvent(userId, id, req.status()));
		return detail(jwt, id).job();
	}

	/** Ask for a fresh match run (e.g. pull-to-refresh). De-duplicated while one is queued. */
	@PostMapping("/refresh")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void refresh(@AuthenticationPrincipal Jwt jwt) {
		UUID userId = userId(jwt);
		if (profiles.findConfirmed(userId).isPresent()) {
			queue.enqueue(JobTasks.MATCH_USER, userId.toString(), "match:" + userId, Duration.ZERO);
		}
	}

	private static String[] citySpellings(ProfileData p) {
		return p.preferredCities().stream()
			.filter(c -> !c.equals("Remote"))
			.flatMap(c -> CityCatalog.spellingsOf(c).stream())
			.distinct()
			.toArray(String[]::new);
	}

	static String sourceLabel(String source) {
		return switch (source) {
			case "greenhouse", "lever", "ashby", "smartrecruiters" -> "Company careers page";
			case "remotive" -> "via Remotive";
			case "adzuna" -> "Jobs by Adzuna";
			case "jooble" -> "via Jooble";
			default -> source;
		};
	}

	private static JobCard card(ResultSet rs) throws SQLException {
		java.sql.Timestamp posted = rs.getTimestamp("posted_at");
		String source = rs.getString("source");
		return new JobCard(rs.getLong("id"), rs.getString("title"), rs.getString("company"), rs.getString("location"),
				rs.getBoolean("remote"), rs.getString("apply_url"), source, sourceLabel(source), rs.getString("salary"),
				posted == null ? null : posted.toInstant(), rs.getBoolean("fresher_friendly"),
				(int) Math.round(rs.getDouble("score") * 100), MatchService.strings(rs.getArray("matched_skills")),
				MatchService.strings(rs.getArray("missing_skills")), rs.getString("reason"), rs.getString("status"));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
