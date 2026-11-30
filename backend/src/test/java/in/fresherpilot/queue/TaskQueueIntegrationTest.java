package in.fresherpilot.queue;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import in.fresherpilot.TestcontainersConfiguration;

@SpringBootTest
@Import({ TestcontainersConfiguration.class, TaskQueueIntegrationTest.Handlers.class })
class TaskQueueIntegrationTest {

	static final AtomicInteger OK_RUNS = new AtomicInteger();

	@TestConfiguration
	static class Handlers {

		@Bean
		TaskHandler okHandler() {
			return new TaskHandler() {
				@Override
				public String type() {
					return "TEST_OK";
				}

				@Override
				public void handle(String payload) {
					OK_RUNS.incrementAndGet();
				}
			};
		}

		@Bean
		TaskHandler failHandler() {
			return new TaskHandler() {
				@Override
				public String type() {
					return "TEST_FAIL";
				}

				@Override
				public void handle(String payload) {
					throw new IllegalStateException("boom");
				}
			};
		}

	}

	@Autowired
	TaskQueue queue;

	@Autowired
	TaskWorker worker;

	@Autowired
	JdbcClient jdbc;

	@BeforeEach
	void clean() {
		jdbc.sql("DELETE FROM task_queue").update();
		OK_RUNS.set(0);
	}

	@Test
	void dedupesWhileActiveAndRunsOnce() {
		queue.enqueue("TEST_OK", "1", "same", Duration.ZERO);
		queue.enqueue("TEST_OK", "2", "same", Duration.ZERO);
		assertThat(queue.isActive("same")).isTrue();
		worker.drain(5);
		assertThat(OK_RUNS.get()).isEqualTo(1);
		assertThat(queue.isActive("same")).isFalse();
		// Once done, the same key can be queued again.
		queue.enqueue("TEST_OK", "3", "same", Duration.ZERO);
		worker.drain(5);
		assertThat(OK_RUNS.get()).isEqualTo(2);
	}

	@Test
	void delayedTasksWaitAndFailuresBackOffThenFail() {
		queue.enqueue("TEST_OK", "later", null, Duration.ofHours(1));
		assertThat(worker.runOnce()).isZero();

		queue.enqueue("TEST_FAIL", "x", null, Duration.ZERO);
		worker.runOnce();
		var row = jdbc.sql("SELECT status, attempts, run_after > now() AS later, last_error FROM task_queue WHERE type = 'TEST_FAIL'")
			.query((rs, n) -> new Object[] { rs.getString(1), rs.getInt(2), rs.getBoolean(3), rs.getString(4) })
			.single();
		assertThat(row).containsExactly("PENDING", 1, true, "boom");

		jdbc.sql("UPDATE task_queue SET run_after = now(), max_attempts = 2 WHERE type = 'TEST_FAIL'").update();
		worker.runOnce();
		assertThat(jdbc.sql("SELECT status FROM task_queue WHERE type = 'TEST_FAIL'").query(String.class).single()).isEqualTo("FAILED");
	}

	@Test
	void unknownTypeFailsSafely() {
		jdbc.sql("INSERT INTO task_queue (type, payload, max_attempts) VALUES ('NOPE', '', 1)").update();
		worker.runOnce();
		assertThat(jdbc.sql("SELECT status FROM task_queue WHERE type = 'NOPE'").query(String.class).single()).isEqualTo("FAILED");
	}

}
