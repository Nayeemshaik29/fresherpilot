package in.fresherpilot.learn;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.learn.ContentCatalog.Roadmap;

/** Roadmap plans, step progress, streaks and "today's task". */
@Service
public class LearnService {

	static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	private final JdbcClient jdbc;

	private final ContentCatalog content;

	private final AuditService audit;

	LearnService(JdbcClient jdbc, ContentCatalog content, AuditService audit) {
		this.jdbc = jdbc;
		this.content = content;
		this.audit = audit;
	}

	public record RoadmapProgress(String roadmapId, Instant startedAt, List<String> completedSteps, int totalSteps,
			boolean done) {
	}

	public record TodayTask(String roadmapId, String stepId) {
	}

	public record Progress(Streaks.Streak streak, List<RoadmapProgress> roadmaps, TodayTask today) {
	}

	@Transactional(readOnly = true)
	public Progress progress(UUID userId) {
		return progress(userId, LocalDate.now(IST));
	}

	Progress progress(UUID userId, LocalDate date) {
		record Plan(String roadmapId, Instant startedAt, Instant lastActivity) {
		}
		List<Plan> plans = jdbc.sql("SELECT roadmap_id, started_at, last_activity_at FROM learning_plans WHERE user_id = ?")
			.param(userId)
			.query((rs, n) -> new Plan(rs.getString(1), rs.getTimestamp(2).toInstant(), rs.getTimestamp(3).toInstant()))
			.list();
		Map<String, Set<String>> doneByRoadmap = new LinkedHashMap<>();
		jdbc.sql("SELECT roadmap_id, step_id FROM learning_progress WHERE user_id = ?").param(userId)
			.query((rs, n) -> Map.entry(rs.getString(1), rs.getString(2)))
			.list()
			.forEach(e -> doneByRoadmap.computeIfAbsent(e.getKey(), k -> new HashSet<>()).add(e.getValue()));

		List<RoadmapProgress> out = new ArrayList<>();
		TodayTask today = null;
		Instant bestActivity = null;
		for (Plan plan : plans) {
			Roadmap rm = content.roadmap(plan.roadmapId()).orElse(null);
			if (rm == null) {
				continue; // roadmap removed from content
			}
			Set<String> done = doneByRoadmap.getOrDefault(rm.id(), Set.of());
			List<String> completed = rm.steps().stream().map(ContentCatalog.Step::id).filter(done::contains).toList();
			boolean finished = completed.size() == rm.steps().size();
			out.add(new RoadmapProgress(rm.id(), plan.startedAt(), completed, rm.steps().size(), finished));
			if (!finished && (bestActivity == null || plan.lastActivity().isAfter(bestActivity))) {
				String next = rm.steps().stream().map(ContentCatalog.Step::id).filter(id -> !done.contains(id)).findFirst().orElseThrow();
				today = new TodayTask(rm.id(), next);
				bestActivity = plan.lastActivity();
			}
		}
		out.sort(Comparator.comparing(RoadmapProgress::startedAt).reversed());
		List<LocalDate> days = jdbc.sql("SELECT day FROM learning_activity WHERE user_id = ? AND day > ? ORDER BY day")
			.params(userId, date.minusDays(400))
			.query(LocalDate.class)
			.list();
		return new Progress(Streaks.compute(days, date), out, today);
	}

	private static LocalDate today() {
		return LocalDate.now(IST);
	}

	@Transactional
	public Progress start(UUID userId, String roadmapId) {
		requireRoadmap(roadmapId);
		jdbc.sql("""
				INSERT INTO learning_plans (user_id, roadmap_id) VALUES (?, ?)
				ON CONFLICT (user_id, roadmap_id) DO UPDATE SET last_activity_at = now()
				""").params(userId, roadmapId).update();
		audit.record(userId, "LEARN_START", roadmapId);
		return progress(userId);
	}

	/** Mark a step done/undone. Completing a step starts the plan if needed and counts toward today's streak. */
	@Transactional
	public Progress setStep(UUID userId, String roadmapId, String stepId, boolean done) {
		Roadmap rm = requireRoadmap(roadmapId);
		if (rm.step(stepId).isEmpty()) {
			throw new NotFoundException("Unknown step.");
		}
		if (done) {
			jdbc.sql("""
					INSERT INTO learning_plans (user_id, roadmap_id) VALUES (?, ?)
					ON CONFLICT (user_id, roadmap_id) DO UPDATE SET last_activity_at = now()
					""").params(userId, roadmapId).update();
			int inserted = jdbc.sql("INSERT INTO learning_progress (user_id, roadmap_id, step_id) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
				.params(userId, roadmapId, stepId).update();
			if (inserted > 0) {
				jdbc.sql("""
						INSERT INTO learning_activity (user_id, day) VALUES (?, ?)
						ON CONFLICT (user_id, day) DO UPDATE SET steps = learning_activity.steps + 1
						""").params(userId, today()).update();
				audit.record(userId, "LEARN_STEP_DONE", roadmapId + "/" + stepId);
			}
		}
		else {
			jdbc.sql("DELETE FROM learning_progress WHERE user_id = ? AND roadmap_id = ? AND step_id = ?")
				.params(userId, roadmapId, stepId).update();
		}
		return progress(userId);
	}

	private Roadmap requireRoadmap(String id) {
		return content.roadmap(id).orElseThrow(() -> new NotFoundException("Unknown roadmap."));
	}

	/** For tests: pretend a step was completed on a given day. */
	void recordActivity(UUID userId, LocalDate day) {
		jdbc.sql("INSERT INTO learning_activity (user_id, day) VALUES (?, ?) ON CONFLICT DO NOTHING").params(userId, day).update();
	}

}
