package in.fresherpilot.jobs;

import java.time.Instant;

/**
 * A posting as a source returns it, before cleaning/classifying.
 * @param remoteRegion free text saying where remote candidates may live (e.g. "Worldwide", "India"), or null
 */
public record RawJob(String externalId, String title, String company, String location, boolean remote,
		String remoteRegion, String applyUrl, String descriptionHtml, String salary, Instant postedAt) {
}
