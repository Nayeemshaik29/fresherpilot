package in.fresherpilot.queue;

import java.time.Duration;

/**
 * Background work queue. Postgres-backed today ({@link PostgresTaskQueue}); the interface exists so a Kafka
 * implementation can replace it without touching producers or handlers.
 */
public interface TaskQueue {

	/**
	 * @param type handler type, e.g. {@code MATCH_USER}
	 * @param payload small string payload (ids, not documents)
	 * @param dedupeKey if non-null, a second enqueue with the same key is ignored while one is pending/running
	 * @param delay run no earlier than now + delay
	 */
	void enqueue(String type, String payload, String dedupeKey, Duration delay);

	default void enqueue(String type, String payload) {
		enqueue(type, payload, null, Duration.ZERO);
	}

	/** True if a task with this dedupe key is waiting or running. */
	boolean isActive(String dedupeKey);

}
