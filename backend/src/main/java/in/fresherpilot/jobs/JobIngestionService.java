package in.fresherpilot.jobs;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import in.fresherpilot.common.HtmlText;
import in.fresherpilot.companies.CompanyCatalog;
import in.fresherpilot.companies.CompanyCatalog.Company;
import in.fresherpilot.companies.CompanyService;
import in.fresherpilot.llm.EmbeddingClient;
import in.fresherpilot.queue.TaskQueue;

/**
 * Pulls every enabled source, keeps India-eligible postings, tags them, upserts by (source, external_id), then queues
 * embeddings for new/changed jobs and re-matching for every confirmed profile.
 */
@Service
public class JobIngestionService {

	static final int EMBED_BATCH = 50;

	/** Free-tier guard: at most this many jobs embedded per run. */
	static final int MAX_EMBED_PER_RUN = 1000;

	private static final Logger log = LoggerFactory.getLogger(JobIngestionService.class);

	private final List<JobSource> sources;

	private final JdbcClient jdbc;

	private final TaskQueue queue;

	private final EmbeddingClient embeddings;

	private final JobsProperties props;

	private final CompanyCatalog catalog;

	private final CompanyService companies;

	JobIngestionService(List<JobSource> sources, JdbcClient jdbc, TaskQueue queue, EmbeddingClient embeddings,
			JobsProperties props, CompanyCatalog catalog, CompanyService companies) {
		this.sources = sources;
		this.jdbc = jdbc;
		this.queue = queue;
		this.embeddings = embeddings;
		this.props = props;
		this.catalog = catalog;
		this.companies = companies;
	}

	public record Result(int fetched, int kept, int inserted, int updated, int removed) {
	}

	public Result ingestAll() {
		int fetched = 0;
		int kept = 0;
		int inserted = 0;
		int updated = 0;
		List<Long> toEmbed = new ArrayList<>();
		for (JobSource source : sources) {
			if (!source.enabled()) {
				continue;
			}
			List<RawJob> raw;
			try {
				raw = source.fetch();
			}
			catch (RuntimeException e) {
				log.warn("Job source {} failed: {}", source.id(), e.toString());
				continue;
			}
			fetched += raw.size();
			for (RawJob r : raw) {
				if (!valid(r) || !JobClassifier.indiaEligible(r)) {
					continue;
				}
				kept++;
				Company company = company(source.id(), r);
				Upserted u = upsert(source.id(), r, company == null ? r.company() : company.name());
				if (company != null) {
					companies.recordContacts(company, HtmlText.toFullPlain(r.descriptionHtml()), r.applyUrl());
				}
				if (u.inserted()) {
					inserted++;
				}
				else {
					updated++;
				}
				if (u.needsEmbedding()) {
					toEmbed.add(u.id());
				}
			}
			log.info("Job source {}: {} fetched", source.id(), raw.size());
		}
		companies.forgetOldContacts();
		int removed = jdbc.sql("DELETE FROM jobs WHERE last_seen_at < now() - (? * interval '1 day')")
			.param(props.retentionDays())
			.update();
		if (embeddings.available()) {
			List<Long> capped = toEmbed.subList(0, Math.min(toEmbed.size(), MAX_EMBED_PER_RUN));
			for (int i = 0; i < capped.size(); i += EMBED_BATCH) {
				List<Long> batch = capped.subList(i, Math.min(i + EMBED_BATCH, capped.size()));
				queue.enqueue(JobTasks.EMBED_JOBS, String.join(",", batch.stream().map(String::valueOf).toList()), null,
						Duration.ZERO);
			}
		}
		// Re-match everyone after embeddings had a head start.
		Duration delay = embeddings.available() ? Duration.ofMinutes(3) : Duration.ZERO;
		for (UUID userId : jdbc.sql("SELECT user_id FROM profiles WHERE status = 'CONFIRMED'").query(UUID.class).list()) {
			queue.enqueue(JobTasks.MATCH_USER, userId.toString(), "match:" + userId, delay);
		}
		Result result = new Result(fetched, kept, inserted, updated, removed);
		log.info("Job ingestion done: {}", result);
		return result;
	}

	private static boolean valid(RawJob r) {
		return notBlank(r.externalId()) && notBlank(r.title()) && notBlank(r.company()) && r.applyUrl() != null
				&& (r.applyUrl().startsWith("https://") || r.applyUrl().startsWith("http://"));
	}

	private record Upserted(long id, boolean inserted, boolean needsEmbedding) {
	}

	/** External ids of board sources are "board:id". */
	private Company company(String source, RawJob r) {
		int colon = r.externalId().indexOf(':');
		return colon < 0 ? null : catalog.byBoard(source, r.externalId().substring(0, colon)).orElse(null);
	}

	private Upserted upsert(String source, RawJob r, String company) {
		String description = HtmlText.toPlain(r.descriptionHtml());
		JobClassifier.Tags tags = JobClassifier.classify(r.title(), description);
		String hash = sha256(r.title() + "\n" + company + "\n" + description);
		return jdbc.sql("""
				INSERT INTO jobs (source, external_id, title, company, location, remote, apply_url, description, salary,
				                  skills, min_years, fresher_friendly, posted_at, content_hash)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
				ON CONFLICT (source, external_id) DO UPDATE SET
				    title = EXCLUDED.title, company = EXCLUDED.company, location = EXCLUDED.location,
				    remote = EXCLUDED.remote, apply_url = EXCLUDED.apply_url, description = EXCLUDED.description,
				    salary = EXCLUDED.salary, skills = EXCLUDED.skills, min_years = EXCLUDED.min_years,
				    fresher_friendly = EXCLUDED.fresher_friendly, posted_at = EXCLUDED.posted_at, last_seen_at = now(),
				    embedding = CASE WHEN jobs.content_hash = EXCLUDED.content_hash THEN jobs.embedding END,
				    content_hash = EXCLUDED.content_hash
				RETURNING id, (xmax = 0) AS inserted, (embedding IS NULL) AS needs_embedding
				""")
			.params(source, truncate(r.externalId(), 200), truncate(r.title(), 300), truncate(company, 200),
					truncate(r.location(), 300), r.remote(), truncate(r.applyUrl(), 1000), description,
					truncate(r.salary(), 200), tags.skills().toArray(String[]::new), tags.minYears(), tags.fresherFriendly(),
					r.postedAt() == null ? null : Timestamp.from(r.postedAt()), hash)
			.query((rs, n) -> new Upserted(rs.getLong(1), rs.getBoolean(2), rs.getBoolean(3)))
			.single();
	}

	private static boolean notBlank(String s) {
		return s != null && !s.isBlank();
	}

	private static String truncate(String s, int max) {
		if (s == null) {
			return null;
		}
		String t = s.strip();
		return t.length() > max ? t.substring(0, max) : t;
	}

	static String sha256(String s) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
