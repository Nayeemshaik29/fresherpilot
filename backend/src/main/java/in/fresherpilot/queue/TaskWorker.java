package in.fresherpilot.queue;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Claims ready tasks with {@code FOR UPDATE SKIP LOCKED}, so several instances can poll safely. Failures retry with
 * exponential backoff (30s, 60s, 120s…) until {@code max_attempts}, then the task is marked FAILED.
 */
@Component
public class TaskWorker {

	private static final Logger log = LoggerFactory.getLogger(TaskWorker.class);

	private static final int BATCH = 10;

	private final JdbcClient jdbc;

	private final Map<String, TaskHandler> handlers;

	TaskWorker(JdbcClient jdbc, List<TaskHandler> handlers) {
		this.jdbc = jdbc;
		this.handlers = handlers.stream().collect(Collectors.toMap(TaskHandler::type, Function.identity()));
	}

	private final AtomicBoolean busy = new AtomicBoolean();

	/**
	 * Runs the batch on its own virtual thread: a long task (job collection takes many minutes on a small server) must
	 * not hold the single scheduler thread, or housekeeping, digests and the daily triggers all stop until it ends.
	 */
	@Scheduled(fixedDelayString = "${app.queue.poll-interval:5s}", initialDelayString = "10s")
	void poll() {
		if (!busy.compareAndSet(false, true)) {
			return;
		}
		Thread.ofVirtual().name("task-worker").start(() -> {
			try {
				runOnce();
			}
			catch (RuntimeException e) {
				log.warn("Task batch failed: {}", e.toString());
			}
			finally {
				busy.set(false);
			}
		});
	}

	/** Processes one batch of ready tasks. Returns how many were claimed. Tests call this directly. */
	public int runOnce() {
		List<Claimed> claimed = jdbc.sql("""
				UPDATE task_queue SET status = 'RUNNING', locked_at = now(), attempts = attempts + 1, updated_at = now()
				WHERE id IN (
				    SELECT id FROM task_queue WHERE status = 'PENDING' AND run_after <= now()
				    ORDER BY run_after, id LIMIT ? FOR UPDATE SKIP LOCKED)
				RETURNING id, type, payload, attempts, max_attempts
				""").param(BATCH)
			.query((rs, n) -> new Claimed(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getInt(5)))
			.list();
		for (Claimed task : claimed) {
			run(task);
		}
		return claimed.size();
	}

	/** Drains the queue (tests and startup); stops after {@code maxRounds} to avoid loops on re-enqueueing handlers. */
	public void drain(int maxRounds) {
		for (int i = 0; i < maxRounds && runOnce() > 0; i++) {
			// keep going
		}
	}

	private void run(Claimed task) {
		TaskHandler handler = handlers.get(task.type());
		try {
			if (handler == null) {
				throw new IllegalStateException("No handler for task type " + task.type());
			}
			handler.handle(task.payload());
			jdbc.sql("UPDATE task_queue SET status = 'DONE', locked_at = NULL, updated_at = now() WHERE id = ?")
				.param(task.id())
				.update();
		}
		catch (Exception e) {
			boolean giveUp = task.attempts() >= task.maxAttempts();
			log.warn("Task {} #{} failed (attempt {}/{}): {}", task.type(), task.id(), task.attempts(), task.maxAttempts(),
					e.toString());
			String err = String.valueOf(e.getMessage());
			jdbc.sql("""
					UPDATE task_queue SET status = ?, locked_at = NULL, updated_at = now(), last_error = ?,
					    run_after = now() + (? * interval '1 second')
					WHERE id = ?
					""").params(giveUp ? "FAILED" : "PENDING", err.substring(0, Math.min(err.length(), 500)),
					30L * (1L << Math.min(task.attempts() - 1, 8)), task.id()).update();
		}
	}

	/** Re-queues tasks stuck in RUNNING for an hour (crashed or restarted instance) and deletes old finished tasks. */
	@Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
	void housekeeping() {
		jdbc.sql("UPDATE task_queue SET status = 'PENDING', locked_at = NULL WHERE status = 'RUNNING' AND locked_at < now() - interval '60 minutes'")
			.update();
		jdbc.sql("DELETE FROM task_queue WHERE status IN ('DONE', 'FAILED') AND updated_at < now() - interval '7 days'")
			.update();
	}

	private record Claimed(long id, String type, String payload, int attempts, int maxAttempts) {
	}

}
