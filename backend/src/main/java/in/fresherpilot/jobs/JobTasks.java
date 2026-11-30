package in.fresherpilot.jobs;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import in.fresherpilot.llm.EmbeddingClient;
import in.fresherpilot.profile.ProfileConfirmedEvent;
import in.fresherpilot.profile.ProfileService;
import in.fresherpilot.queue.TaskHandler;
import in.fresherpilot.queue.TaskQueue;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

/** Task types, their handlers, and what enqueues them (daily cron, startup, profile confirmation). */
@Configuration(proxyBeanMethods = false)
public class JobTasks {

	public static final String INGEST = "INGEST_JOBS";

	public static final String EMBED_JOBS = "EMBED_JOBS";

	public static final String EMBED_PROFILE = "EMBED_PROFILE";

	public static final String MATCH_USER = "MATCH_USER";

	@Bean
	TaskHandler ingestHandler(JobIngestionService ingestion) {
		return handler(INGEST, p -> ingestion.ingestAll());
	}

	@Bean
	TaskHandler matchHandler(MatchService matches) {
		return handler(MATCH_USER, p -> matches.matchUser(UUID.fromString(p)));
	}

	@Bean
	TaskHandler embedJobsHandler(EmbeddingClient embeddings, JdbcClient jdbc) {
		return handler(EMBED_JOBS, payload -> {
			if (!embeddings.available()) {
				return;
			}
			List<Long> ids = Arrays.stream(payload.split(",")).map(Long::valueOf).toList();
			record Row(long id, String text) {
			}
			List<Row> rows = jdbc.sql("""
					SELECT id, title || E'\\n' || array_to_string(skills, ', ') || E'\\n' || left(coalesce(description, ''), 2000)
					FROM jobs WHERE id = ANY(?) AND embedding IS NULL
					""").param(ids.toArray(Long[]::new)).query((rs, n) -> new Row(rs.getLong(1), rs.getString(2))).list();
			if (rows.isEmpty()) {
				return;
			}
			List<float[]> vectors = embeddings.embed(rows.stream().map(Row::text).toList());
			for (int i = 0; i < rows.size(); i++) {
				jdbc.sql("UPDATE jobs SET embedding = CAST(? AS vector) WHERE id = ?")
					.params(EmbeddingClient.toPgVector(vectors.get(i)), rows.get(i).id())
					.update();
			}
		});
	}

	@Bean
	TaskHandler embedProfileHandler(EmbeddingClient embeddings, ProfileService profiles, JdbcClient jdbc) {
		return handler(EMBED_PROFILE, payload -> {
			UUID userId = UUID.fromString(payload);
			if (!embeddings.available()) {
				return;
			}
			profiles.findConfirmed(userId).ifPresent(p -> {
				String text = MatchService.profileText(p);
				String hash = JobIngestionService.sha256(text);
				boolean same = jdbc.sql("SELECT embedding_hash = ? AND embedding IS NOT NULL FROM profiles WHERE user_id = ?")
					.params(hash, userId).query(Boolean.class).optional().orElse(false);
				if (!same) {
					float[] v = embeddings.embed(List.of(text)).getFirst();
					jdbc.sql("UPDATE profiles SET embedding = CAST(? AS vector), embedding_hash = ? WHERE user_id = ?")
						.params(EmbeddingClient.toPgVector(v), hash, userId).update();
				}
			});
		});
	}

	private static TaskHandler handler(String type, ThrowingConsumer body) {
		return new TaskHandler() {
			@Override
			public String type() {
				return type;
			}

			@Override
			public void handle(String payload) throws Exception {
				body.accept(payload);
			}
		};
	}

	@FunctionalInterface
	interface ThrowingConsumer {

		void accept(String payload) throws Exception;

	}

	/** Enqueues work; scheduling only runs when app.scheduling.enabled (off in tests). */
	@Component
	static class Triggers {

		private final TaskQueue queue;

		private final EmbeddingClient embeddings;

		private final JobsProperties props;

		Triggers(TaskQueue queue, EmbeddingClient embeddings, JobsProperties props) {
			this.queue = queue;
			this.embeddings = embeddings;
			this.props = props;
		}

		@Scheduled(cron = "${app.jobs.ingest-cron}", zone = "Asia/Kolkata")
		@SchedulerLock(name = "job-ingestion", lockAtMostFor = "PT30M")
		void daily() {
			queue.enqueue(INGEST, "", "ingest", Duration.ZERO);
		}

		@EventListener(ApplicationReadyEvent.class)
		void onStartup() {
			if (props.ingestOnStartup()) {
				queue.enqueue(INGEST, "", "ingest", Duration.ofSeconds(5));
			}
		}

		/** After the user saves their profile: embed it, then match. */
		@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
		void onProfileConfirmed(ProfileConfirmedEvent event) {
			String id = event.userId().toString();
			if (embeddings.available()) {
				queue.enqueue(EMBED_PROFILE, id, "embed-profile:" + id, Duration.ZERO);
			}
			queue.enqueue(MATCH_USER, id, "match:" + id, embeddings.available() ? Duration.ofSeconds(15) : Duration.ZERO);
		}

	}

}
