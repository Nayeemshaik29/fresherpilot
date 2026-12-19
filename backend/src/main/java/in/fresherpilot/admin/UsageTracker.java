package in.fresherpilot.admin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Estimates time spent: on a signed-in request, adds the gap since the user's previous request to today's total when
 * the gap is under 5 minutes (a longer gap starts a new visit). Writes at most once per user every 30 seconds.
 * Stores no IP address, device or location. A failure here never breaks the request.
 */
@Component
public class UsageTracker {

	private static final Logger log = LoggerFactory.getLogger(UsageTracker.class);

	private static final long MIN_GAP_MS = 30_000;

	private final JdbcClient jdbc;

	private final Map<UUID, Long> lastWrite = new ConcurrentHashMap<>();

	UsageTracker(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public void touch(UUID userId) {
		long now = System.currentTimeMillis();
		Long prev = lastWrite.get(userId);
		if (prev != null && now - prev < MIN_GAP_MS) {
			return;
		}
		lastWrite.put(userId, now);
		if (lastWrite.size() > 50_000) {
			lastWrite.clear();
		}
		try {
			jdbc.sql("""
					INSERT INTO usage_days (user_id, day, first_seen, last_seen, active_seconds, visits)
					VALUES (?, (now() AT TIME ZONE 'Asia/Kolkata')::date, now(), now(), 0, 1)
					ON CONFLICT (user_id, day) DO UPDATE SET
					  active_seconds = usage_days.active_seconds
					    + CASE WHEN now() - usage_days.last_seen <= interval '5 minutes'
					           THEN extract(epoch FROM now() - usage_days.last_seen)::int ELSE 0 END,
					  visits = usage_days.visits + CASE WHEN now() - usage_days.last_seen > interval '5 minutes' THEN 1 ELSE 0 END,
					  last_seen = now()""")
				.param(userId).update();
		}
		catch (RuntimeException e) {
			log.warn("usage tracking failed: {}", e.getClass().getSimpleName());
		}
	}

}
