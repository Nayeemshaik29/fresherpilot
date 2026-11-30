package in.fresherpilot.gmail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param redirectUri must be registered in Google Cloud exactly (e.g. http://localhost:5173/api/gmail/oauth/callback)
 * @param syncDays how far back each sync looks
 * @param maxMessages cap per sync (free-tier and privacy friendly)
 * @param retentionDays stored job emails are deleted after this
 */
@ConfigurationProperties("app.gmail")
public record GmailProperties(String redirectUri, String authUri, String tokenUri, String revokeUri, String apiBase,
		int syncDays, int maxMessages, int retentionDays, String syncCron) {
}
