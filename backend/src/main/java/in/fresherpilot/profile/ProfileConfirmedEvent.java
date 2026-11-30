package in.fresherpilot.profile;

import java.util.UUID;

/** Published when a user saves (confirms) their profile, so job matching can re-run. */
public record ProfileConfirmedEvent(UUID userId) {
}
