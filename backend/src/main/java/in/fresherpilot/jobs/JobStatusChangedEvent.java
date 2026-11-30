package in.fresherpilot.jobs;

import java.util.UUID;

/** A user saved / un-saved / hid a matched job. The tracker listens to keep "Saved" in sync. */
public record JobStatusChangedEvent(UUID userId, long jobId, String status) {
}
