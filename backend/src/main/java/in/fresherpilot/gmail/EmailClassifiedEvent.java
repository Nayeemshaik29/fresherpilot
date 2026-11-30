package in.fresherpilot.gmail;

import java.util.UUID;

/** A new job email was stored and classified. scam = category SCAM or medium/high scam risk. */
public record EmailClassifiedEvent(UUID userId, long emailId, String category, String company, String role,
		String senderDomain, boolean scam) {
}
