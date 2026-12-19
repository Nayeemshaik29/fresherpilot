package in.fresherpilot.admin;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.billing.BillingProperties;
import in.fresherpilot.common.NotFoundException;

/**
 * The owner's view of who uses the app. Only ADMIN_EMAILS may call it (everyone else gets "not found").
 * Shows names, emails, cities the users typed themselves, and application company/role: never resume text, email
 * bodies, phone numbers, or Gmail content.
 */
@Service
public class AdminService {

	/** Actions the system or the owner performs, not the user: they must not count as the user being active. */
	private static final String NOT_USER_ACTIONS = "('DIGEST_SENT','DIGEST_EMAIL_OPT_IN','DIGEST_EMAIL_OPT_OUT','LLM_CALL','GMAIL_SYNC','PAYMENT_PAID','PAYMENT_REJECTED','TOKENS_REVOKED','ACCOUNT_DELETED')";

	/** One row per (user, IST day) the user did something: audit actions before usage tracking existed, plus usage_days. */
	private static final String ACTIVE_DAYS = """
			active_days AS (
			  SELECT user_id, (created_at AT TIME ZONE 'Asia/Kolkata')::date AS day FROM audit_log
			  WHERE user_id IS NOT NULL AND action NOT IN %s
			  UNION
			  SELECT user_id, day FROM usage_days
			)""".formatted(NOT_USER_ACTIONS);

	private static final String TODAY = "(now() AT TIME ZONE 'Asia/Kolkata')::date";

	/** The city a user typed in their contact details, else the first preferred city in their profile. */
	private static final String CITY = "initcap(lower(nullif(trim(coalesce(nullif(trim(pc.current_city), ''), p.preferred_cities[1])), '')))";

	public record Totals(int users, int newLast7Days, int newLast30Days, int activeToday, int active7Days, int active30Days,
			int returning30Days, int proUsers, int profilesConfirmed, int usersWithApplications, int usersApplied, int usersInterviewed) {
	}

	public record Day(String day, int signups, int active) {
	}

	public record Count(String label, int count) {
	}

	public record Recent(String name, String company, String role, String stage, Instant at) {
	}

	public record Overview(Totals totals, List<Day> days, List<Count> activeDaysSpread, List<Count> cities, int usersWithoutCity,
			List<Count> stages, List<Count> topCompanies, List<Recent> recentApplications, List<Count> actions, double avgMinutesPerActiveDay,
			String timeTrackingSince) {
	}

	public record UserRow(UUID id, String name, String email, Instant joinedAt, Instant lastActiveAt, int activeDays, int minutes, int visits,
			String city, int applications, int applied, boolean pro) {
	}

	public record Application(String company, String role, String stage, Instant updatedAt) {
	}

	public record ActionRow(String action, Instant at) {
	}

	public record UsageDay(String day, int minutes, int visits) {
	}

	public record UserDetail(UserRow user, List<Application> applications, List<ActionRow> recentActions, List<UsageDay> usage,
			int interviews, int learningSteps, int jobsSaved) {
	}

	private final JdbcClient jdbc;

	private final BillingProperties props;

	AdminService(JdbcClient jdbc, BillingProperties props) {
		this.jdbc = jdbc;
		this.props = props;
	}

	/** Not tied to UPI being on: the owner needs this before any payment exists. */
	public boolean isAdmin(String email) {
		return props.isAdmin(email);
	}

	void require(String email) {
		if (!isAdmin(email)) {
			throw new NotFoundException("Not found.");
		}
	}

	@Transactional(readOnly = true)
	public Overview overview(String adminEmail) {
		require(adminEmail);
		Totals totals = jdbc.sql("""
				WITH %s,
				per_user AS (SELECT user_id, count(DISTINCT day) FILTER (WHERE day > %s - 30) AS d30 FROM active_days GROUP BY user_id)
				SELECT
				  (SELECT count(*) FROM users),
				  (SELECT count(*) FROM users WHERE created_at > now() - interval '7 days'),
				  (SELECT count(*) FROM users WHERE created_at > now() - interval '30 days'),
				  (SELECT count(DISTINCT user_id) FROM active_days WHERE day = %s),
				  (SELECT count(DISTINCT user_id) FROM active_days WHERE day > %s - 7),
				  (SELECT count(DISTINCT user_id) FROM active_days WHERE day > %s - 30),
				  (SELECT count(*) FROM per_user WHERE d30 >= 2),
				  (SELECT count(*) FROM users WHERE pro_until > now()),
				  (SELECT count(*) FROM profiles WHERE status = 'CONFIRMED'),
				  (SELECT count(DISTINCT user_id) FROM applications),
				  (SELECT count(DISTINCT user_id) FROM applications WHERE stage <> 'SAVED'),
				  (SELECT count(DISTINCT user_id) FROM interviews)""".formatted(ACTIVE_DAYS, TODAY, TODAY, TODAY, TODAY))
			.query((rs, n) -> new Totals(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7),
					rs.getInt(8), rs.getInt(9), rs.getInt(10), rs.getInt(11), rs.getInt(12)))
			.single();

		List<Day> days = jdbc.sql("""
				WITH %s,
				d AS (SELECT generate_series(%s - 29, %s, interval '1 day')::date AS day)
				SELECT d.day::text,
				  (SELECT count(*) FROM users u WHERE (u.created_at AT TIME ZONE 'Asia/Kolkata')::date = d.day),
				  (SELECT count(DISTINCT a.user_id) FROM active_days a WHERE a.day = d.day)
				FROM d ORDER BY d.day""".formatted(ACTIVE_DAYS, TODAY, TODAY))
			.query((rs, n) -> new Day(rs.getString(1), rs.getInt(2), rs.getInt(3))).list();

		// How many different days each person has come back on: 1 = tried it once.
		List<Count> rawSpread = jdbc.sql("""
				WITH %s,
				per AS (SELECT user_id, count(DISTINCT day) AS n FROM active_days GROUP BY user_id)
				SELECT label, count(*) FROM (
				  SELECT CASE WHEN n = 1 THEN '1 day' WHEN n <= 3 THEN '2-3 days' WHEN n <= 7 THEN '4-7 days' ELSE '8+ days' END AS label FROM per
				  UNION ALL SELECT '0 days' FROM users u WHERE NOT EXISTS (SELECT 1 FROM per WHERE per.user_id = u.id)) t
				GROUP BY label""".formatted(ACTIVE_DAYS))
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2))).list();
		List<String> order = List.of("0 days", "1 day", "2-3 days", "4-7 days", "8+ days");
		List<Count> spread = order.stream().map(l -> new Count(l, spreadOf(rawSpread, l))).toList();

		List<Count> cities = jdbc.sql("""
				SELECT %s AS city, count(*) FROM users u LEFT JOIN profile_contacts pc ON pc.user_id = u.id LEFT JOIN profiles p ON p.user_id = u.id
				GROUP BY city HAVING %s IS NOT NULL ORDER BY count(*) DESC, city LIMIT 12""".formatted(CITY, CITY))
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2))).list();

		List<Count> stages = jdbc.sql("SELECT stage, count(*) FROM applications GROUP BY stage ORDER BY count(*) DESC")
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2))).list();
		List<Count> companies = jdbc.sql("SELECT company, count(*) FROM applications WHERE stage <> 'SAVED' GROUP BY company ORDER BY count(*) DESC, company LIMIT 10")
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2))).list();
		List<Recent> recent = jdbc.sql("""
				SELECT coalesce(u.name, u.email), a.company, a.role, a.stage, a.stage_changed_at FROM applications a JOIN users u ON u.id = a.user_id
				WHERE a.stage <> 'SAVED' ORDER BY a.stage_changed_at DESC LIMIT 15""")
			.query((rs, n) -> new Recent(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getTimestamp(5).toInstant())).list();

		List<Count> actions = jdbc.sql("""
				SELECT action, count(*) FROM audit_log WHERE created_at > now() - interval '30 days' AND user_id IS NOT NULL
				  AND action NOT IN %s GROUP BY action ORDER BY count(*) DESC LIMIT 12""".formatted(NOT_USER_ACTIONS))
			.query((rs, n) -> new Count(rs.getString(1), rs.getInt(2))).list();

		Double avg = jdbc.sql("SELECT avg(active_seconds) / 60.0 FROM usage_days WHERE active_seconds > 0").query(Double.class).optional().orElse(null);
		String since = jdbc.sql("SELECT min(day)::text FROM usage_days").query(String.class).optional().orElse(null);
		return new Overview(totals, days, spread, cities, Math.max(0, totals.users() - withCityUsers()), stages, companies, recent, actions,
				avg == null ? 0 : Math.round(avg * 10) / 10.0, since);
	}

	private int withCityUsers() {
		return jdbc.sql("""
				SELECT count(*) FROM users u LEFT JOIN profile_contacts pc ON pc.user_id = u.id LEFT JOIN profiles p ON p.user_id = u.id
				WHERE %s IS NOT NULL""".formatted(CITY)).query(Integer.class).single();
	}

	private static int spreadOf(List<Count> l, String label) {
		return l.stream().filter(c -> c.label().equals(label)).mapToInt(Count::count).sum();
	}

	/** Everyone, newest activity first. The browser filters by name or email, so no personal data goes in a URL. */
	@Transactional(readOnly = true)
	public List<UserRow> users(String adminEmail) {
		require(adminEmail);
		return jdbc.sql(USER_SQL + " ORDER BY last_active DESC NULLS LAST, u.created_at DESC LIMIT 1000").query(AdminService::userRow).list();
	}

	@Transactional(readOnly = true)
	public UserDetail user(String adminEmail, UUID id) {
		require(adminEmail);
		UserRow row = jdbc.sql(USER_SQL + " AND u.id = ?").param(id).query(AdminService::userRow).optional()
			.orElseThrow(() -> new NotFoundException("Not found."));
		List<Application> apps = jdbc.sql("SELECT company, role, stage, stage_changed_at FROM applications WHERE user_id = ? ORDER BY stage_changed_at DESC LIMIT 100")
			.param(id).query((rs, n) -> new Application(rs.getString(1), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant())).list();
		// The action name only: the audit "detail" can hold email domains or ids.
		List<ActionRow> actions = jdbc.sql("SELECT action, created_at FROM audit_log WHERE user_id = ? AND action NOT IN %s ORDER BY created_at DESC LIMIT 30".formatted(NOT_USER_ACTIONS))
			.param(id).query((rs, n) -> new ActionRow(rs.getString(1), rs.getTimestamp(2).toInstant())).list();
		List<UsageDay> usage = jdbc.sql("SELECT day::text, active_seconds / 60, visits FROM usage_days WHERE user_id = ? ORDER BY day DESC LIMIT 14")
			.param(id).query((rs, n) -> new UsageDay(rs.getString(1), rs.getInt(2), rs.getInt(3))).list();
		int interviews = jdbc.sql("SELECT count(*) FROM interviews WHERE user_id = ?").param(id).query(Integer.class).single();
		int steps = jdbc.sql("SELECT count(*) FROM learning_progress WHERE user_id = ?").param(id).query(Integer.class).single();
		int saved = jdbc.sql("SELECT count(*) FROM job_matches WHERE user_id = ? AND status = 'SAVED'").param(id).query(Integer.class).single();
		return new UserDetail(row, apps, actions, usage, interviews, steps, saved);
	}

	private static final String USER_SQL = """
			SELECT u.id, u.name, u.email, u.created_at,
			  greatest((SELECT max(last_seen) FROM usage_days d WHERE d.user_id = u.id),
			           (SELECT max(created_at) FROM audit_log l WHERE l.user_id = u.id AND l.action NOT IN %s)) AS last_active,
			  (SELECT count(DISTINCT day) FROM (
			     SELECT (created_at AT TIME ZONE 'Asia/Kolkata')::date AS day FROM audit_log l WHERE l.user_id = u.id AND l.action NOT IN %s
			     UNION SELECT day FROM usage_days d WHERE d.user_id = u.id) x) AS active_days,
			  coalesce((SELECT sum(active_seconds) / 60 FROM usage_days d WHERE d.user_id = u.id), 0) AS minutes,
			  coalesce((SELECT sum(visits) FROM usage_days d WHERE d.user_id = u.id), 0) AS visits,
			  %s AS city,
			  (SELECT count(*) FROM applications a WHERE a.user_id = u.id) AS apps,
			  (SELECT count(*) FROM applications a WHERE a.user_id = u.id AND a.stage <> 'SAVED') AS applied,
			  coalesce(u.pro_until > now(), false) AS pro
			FROM users u LEFT JOIN profile_contacts pc ON pc.user_id = u.id LEFT JOIN profiles p ON p.user_id = u.id
			WHERE true""".formatted(NOT_USER_ACTIONS, NOT_USER_ACTIONS, CITY);

	private static UserRow userRow(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
		return new UserRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getTimestamp(4).toInstant(),
				rs.getTimestamp(5) == null ? null : rs.getTimestamp(5).toInstant(), rs.getInt(6), rs.getInt(7), rs.getInt(8), rs.getString(9),
				rs.getInt(10), rs.getInt(11), rs.getBoolean(12));
	}

}
