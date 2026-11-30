package in.fresherpilot.learn;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import in.fresherpilot.learn.ContentCatalog.LearnRef;

/**
 * The unique feature: across every job a user matched, which skills do employers ask for that the user lacks?
 * "60% of your matched jobs want Docker" → a free learning link for each gap. Pure SQL over job_matches + jobs; no LLM,
 * so it costs nothing and never invents links.
 */
@Service
public class SkillGapService {

	/** Below this many matched jobs, percentages are noise. */
	static final int MIN_JOBS = 3;

	static final int MAX_GAPS = 8;

	private final JdbcClient jdbc;

	private final ContentCatalog content;

	SkillGapService(JdbcClient jdbc, ContentCatalog content) {
		this.jdbc = jdbc;
		this.content = content;
	}

	public record Gap(String skill, int jobs, int percent, LearnRef learn) {
	}

	public record Strength(String skill, int jobs, int percent) {
	}

	/** state: NO_MATCHES (no profile/matches yet), NOT_ENOUGH_DATA (< 3 jobs), READY. */
	public record Report(String state, int matchedJobs, List<Gap> gaps, List<Strength> strengths) {
	}

	public Report report(UUID userId) {
		int total = jdbc.sql("SELECT count(*) FROM job_matches WHERE user_id = ? AND status <> 'HIDDEN'").param(userId)
			.query(Integer.class).single();
		if (total == 0) {
			return new Report("NO_MATCHES", 0, List.of(), List.of());
		}
		if (total < MIN_JOBS) {
			return new Report("NOT_ENOUGH_DATA", total, List.of(), List.of());
		}
		record Count(String skill, int jobs, boolean have) {
		}
		List<Count> counts = jdbc.sql("""
				WITH mine AS (
				    SELECT lower(s) AS s FROM profiles p, unnest(p.skills) s WHERE p.user_id = ?
				)
				SELECT s AS skill, count(*) AS jobs, lower(s) IN (SELECT s FROM mine) AS have
				FROM job_matches m JOIN jobs j ON j.id = m.job_id, unnest(j.skills) s
				WHERE m.user_id = ? AND m.status <> 'HIDDEN'
				GROUP BY s
				ORDER BY count(*) DESC, s
				""").params(userId, userId)
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2), rs.getBoolean(3)))
			.list();
		List<Gap> gaps = counts.stream().filter(c -> !c.have())
			.limit(MAX_GAPS)
			.map(c -> new Gap(c.skill(), c.jobs(), pct(c.jobs(), total), content.learnFor(c.skill())))
			.toList();
		List<Strength> strengths = counts.stream().filter(Count::have).limit(5)
			.map(c -> new Strength(c.skill(), c.jobs(), pct(c.jobs(), total)))
			.toList();
		return new Report("READY", total, gaps, strengths);
	}

	private static int pct(int part, int total) {
		return (int) Math.round(100.0 * part / total);
	}

}
