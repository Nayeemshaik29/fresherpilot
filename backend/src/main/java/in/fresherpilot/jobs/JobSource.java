package in.fresherpilot.jobs;

import java.util.List;

/**
 * A legal, public job source (official APIs or public company job-board JSON only; never scraping).
 * Implementations should stay well inside each provider's rate limits: ingestion runs once a day.
 */
public interface JobSource {

	/** Stored in jobs.source, e.g. "greenhouse". */
	String id();

	boolean enabled();

	/** Failures should throw; ingestion logs them and moves on to the next source. */
	List<RawJob> fetch();

}
