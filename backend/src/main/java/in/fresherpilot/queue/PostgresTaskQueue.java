package in.fresherpilot.queue;

import java.time.Duration;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class PostgresTaskQueue implements TaskQueue {

	private final JdbcClient jdbc;

	PostgresTaskQueue(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void enqueue(String type, String payload, String dedupeKey, Duration delay) {
		jdbc.sql("""
				INSERT INTO task_queue (type, payload, dedupe_key, run_after)
				VALUES (?, ?, ?, now() + (? * interval '1 millisecond'))
				ON CONFLICT (dedupe_key) WHERE status IN ('PENDING', 'RUNNING') AND dedupe_key IS NOT NULL
				DO NOTHING
				""").params(type, payload, dedupeKey, delay.toMillis()).update();
		// run_after uses the DB clock (same clock the worker compares against), so app/DB clock skew can't delay tasks.
	}

	@Override
	public boolean isActive(String dedupeKey) {
		return jdbc.sql("SELECT EXISTS (SELECT 1 FROM task_queue WHERE dedupe_key = ? AND status IN ('PENDING', 'RUNNING'))")
			.param(dedupeKey)
			.query(Boolean.class)
			.single();
	}

}
