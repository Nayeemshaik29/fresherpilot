package in.fresherpilot.notify;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.learn.ContentCatalog;
import in.fresherpilot.learn.LearnService;
import in.fresherpilot.queue.TaskHandler;
import in.fresherpilot.queue.TaskQueue;
import in.fresherpilot.user.UserService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import tools.jackson.databind.json.JsonMapper;

/**
 * The daily digest: new matches, emails to reply to, scam alerts, interviews and today's learning step. Sent by push
 * (installed PWA) and/or email (opt-in) at the user's chosen hour (IST). Nothing to say → nothing sent.
 */
@Service
public class DigestService {

	public static final String TASK = "SEND_DIGEST";

	static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	private static final Logger log = LoggerFactory.getLogger(DigestService.class);

	private final JdbcClient jdbc;

	private final NotificationService notifications;

	private final EmailSender email;

	private final LearnService learn;

	private final ContentCatalog content;

	private final UserService users;

	private final AuditService audit;

	private final AuthProperties auth;

	private final TaskQueue queue;

	private final JsonMapper json;

	DigestService(JdbcClient jdbc, NotificationService notifications, EmailSender email, LearnService learn,
			ContentCatalog content, UserService users, AuditService audit, AuthProperties auth, TaskQueue queue, JsonMapper json) {
		this.jdbc = jdbc;
		this.notifications = notifications;
		this.email = email;
		this.learn = learn;
		this.content = content;
		this.users = users;
		this.audit = audit;
		this.auth = auth;
		this.queue = queue;
		this.json = json;
	}

	public record Digest(int newJobs, List<String> topJobs, int emailsToReply, int scamAlerts, int interviews,
			String todayStep, String todayRoadmap, int streak) {

		boolean isEmpty() {
			return newJobs == 0 && emailsToReply == 0 && scamAlerts == 0 && interviews == 0 && todayStep == null;
		}

		/** One short line for a notification (simple English, ~150 chars). */
		String summary() {
			List<String> parts = new ArrayList<>();
			if (scamAlerts > 0) {
				parts.add("⚠ " + scamAlerts + " possible job scam" + (scamAlerts > 1 ? "s" : ""));
			}
			if (newJobs > 0) {
				parts.add(newJobs + " new job" + (newJobs > 1 ? "s" : ""));
			}
			if (emailsToReply > 0) {
				parts.add(emailsToReply + " email" + (emailsToReply > 1 ? "s" : "") + " to reply");
			}
			if (interviews > 0) {
				parts.add(interviews + " interview" + (interviews > 1 ? "s" : "") + " in progress");
			}
			if (todayStep != null) {
				parts.add("Learn: " + todayStep);
			}
			return String.join(" · ", parts);
		}

	}

	public Digest build(UUID userId) {
		var since = jdbc.sql("SELECT last_digest_at FROM notification_settings WHERE user_id = ?").param(userId)
			.query(java.sql.Timestamp.class).optional().orElse(null);
		java.sql.Timestamp from = since != null ? since : java.sql.Timestamp.from(java.time.Instant.now().minus(Duration.ofDays(1)));
		int newJobs = jdbc.sql("SELECT count(*) FROM job_matches WHERE user_id = ? AND status = 'NEW' AND matched_at > ?")
			.params(userId, from).query(Integer.class).single();
		List<String> top = jdbc.sql("""
				SELECT j.title || ' at ' || j.company FROM job_matches m JOIN jobs j ON j.id = m.job_id
				WHERE m.user_id = ? AND m.status = 'NEW' AND m.matched_at > ? ORDER BY m.score DESC LIMIT 3
				""").params(userId, from).query(String.class).list();
		int toReply = jdbc.sql("SELECT count(*) FROM inbox_emails WHERE user_id = ? AND needs_reply AND status = 'NEW' AND category <> 'SCAM'")
			.param(userId).query(Integer.class).single();
		int scams = jdbc.sql("SELECT count(*) FROM inbox_emails WHERE user_id = ? AND created_at > ? AND (category = 'SCAM' OR scam_risk IN ('MEDIUM','HIGH'))")
			.params(userId, from).query(Integer.class).single();
		int interviews = jdbc.sql("SELECT count(*) FROM applications WHERE user_id = ? AND stage = 'INTERVIEW'").param(userId)
			.query(Integer.class).single();
		var progress = learn.progress(userId);
		String step = null;
		String roadmap = null;
		if (progress.today() != null) {
			var rm = content.roadmap(progress.today().roadmapId());
			roadmap = rm.map(ContentCatalog.Roadmap::title).orElse(null);
			step = rm.flatMap(r -> r.step(progress.today().stepId())).map(ContentCatalog.Step::title).orElse(null);
		}
		return new Digest(newJobs, top, toReply, scams, interviews, step, roadmap, progress.streak().current());
	}

	/** Builds and sends today's digest on the enabled channels. Returns the channels used. */
	public List<String> send(UUID userId) {
		var settings = notifications.settings(userId);
		Digest d = build(userId);
		List<String> channels = new ArrayList<>();
		if (!d.isEmpty()) {
			if (settings.digestPush() && settings.devices() > 0) {
				String payload = json.writeValueAsString(java.util.Map.of("title", "Your FresherPilot plan for today",
						"body", d.summary(), "url", d.scamAlerts() > 0 ? "/inbox" : "/", "tag", "daily-digest"));
				if (notifications.pushToUser(userId, payload) > 0) {
					channels.add("push");
				}
			}
			if (settings.digestEmail() && email.available()) {
				try {
					String to = users.get(userId).getEmail();
					String unsub = auth.frontendUrl().replaceAll("/$", "") + "/api/notifications/unsubscribe?u=" + userId + "&sig="
							+ notifications.unsubscribeSignature(userId);
					email.send(to, subject(d), html(d, unsub), text(d, unsub), unsub);
					channels.add("email");
				}
				catch (RuntimeException e) {
					log.warn("Digest email failed for {}: {}", userId, e.toString());
				}
			}
		}
		jdbc.sql("""
				INSERT INTO notification_settings (user_id, last_digest_on, last_digest_at) VALUES (?, ?, now())
				ON CONFLICT (user_id) DO UPDATE SET last_digest_on = EXCLUDED.last_digest_on, last_digest_at = now()
				""").params(userId, LocalDate.now(IST)).update();
		if (!channels.isEmpty()) {
			audit.record(userId, "DIGEST_SENT", String.join(",", channels));
		}
		return channels;
	}

	static String subject(Digest d) {
		return d.scamAlerts() > 0 ? "⚠ Job scam alert + your plan for today" : "Your FresherPilot plan for today";
	}

	String html(Digest d, String unsubscribeUrl) {
		String app = HtmlUtils.htmlEscape(auth.frontendUrl());
		StringBuilder sb = new StringBuilder("<div style=\"font-family:system-ui,sans-serif;max-width:560px;margin:auto;color:#111\">")
			.append("<h2 style=\"color:#4f46e5\">Your plan for today</h2>");
		if (d.scamAlerts() > 0) {
			sb.append("<p style=\"background:#fee2e2;color:#991b1b;padding:12px;border-radius:8px\"><b>⚠ ").append(d.scamAlerts())
				.append(" email(s) look like job scams.</b> Never pay to get a job. <a href=\"").append(app).append("/inbox\">Check them</a></p>");
		}
		if (d.newJobs() > 0) {
			sb.append("<h3>").append(d.newJobs()).append(" new job match(es)</h3><ul>");
			d.topJobs().forEach(j -> sb.append("<li>").append(HtmlUtils.htmlEscape(j)).append("</li>"));
			sb.append("</ul><p><a href=\"").append(app).append("/jobs\">See all jobs</a></p>");
		}
		if (d.emailsToReply() > 0) {
			sb.append("<p>📩 ").append(d.emailsToReply()).append(" recruiter email(s) waiting for your reply. <a href=\"").append(app).append("/inbox\">Reply</a></p>");
		}
		if (d.interviews() > 0) {
			sb.append("<p>🎯 ").append(d.interviews()).append(" application(s) at interview stage. Good luck!</p>");
		}
		if (d.todayStep() != null) {
			sb.append("<p>📚 Today's learning: <b>").append(HtmlUtils.htmlEscape(d.todayStep())).append("</b> (")
				.append(HtmlUtils.htmlEscape(d.todayRoadmap())).append(")");
			if (d.streak() > 0) {
				sb.append(" · 🔥 ").append(d.streak()).append("-day streak");
			}
			sb.append(" <a href=\"").append(app).append("/learn\">Start</a></p>");
		}
		sb.append("<p style=\"color:#666;font-size:12px\">You get this because you turned on email digests. <a href=\"")
			.append(HtmlUtils.htmlEscape(unsubscribeUrl)).append("\">Unsubscribe</a></p></div>");
		return sb.toString();
	}

	String text(Digest d, String unsubscribeUrl) {
		StringBuilder sb = new StringBuilder("Your FresherPilot plan for today\n\n").append(d.summary()).append("\n");
		d.topJobs().forEach(j -> sb.append("- ").append(j).append('\n'));
		return sb.append("\nOpen the app: ").append(auth.frontendUrl()).append("\n\nUnsubscribe: ").append(unsubscribeUrl).toString();
	}

	// ---------------------------------------------------------------- scheduling

	/** Every hour on the hour (IST): queue a digest for users whose chosen hour it is and who haven't had one today. */
	@Scheduled(cron = "${app.notify.digest-cron}", zone = "Asia/Kolkata")
	@SchedulerLock(name = "daily-digest", lockAtMostFor = "PT20M")
	void hourly() {
		enqueueDue(ZonedDateTime.now(IST));
	}

	int enqueueDue(ZonedDateTime nowIst) {
		List<UUID> due = jdbc.sql("""
				SELECT u.id FROM users u LEFT JOIN notification_settings s ON s.user_id = u.id
				WHERE coalesce(s.digest_hour, 8) = ?
				  AND (s.last_digest_on IS NULL OR s.last_digest_on < ?)
				  AND ((coalesce(s.digest_push, true) AND EXISTS (SELECT 1 FROM push_subscriptions p WHERE p.user_id = u.id))
				       OR coalesce(s.digest_email, false))
				""").params(nowIst.getHour(), nowIst.toLocalDate()).query(UUID.class).list();
		for (UUID id : due) {
			queue.enqueue(TASK, id.toString(), "digest:" + id + ":" + nowIst.toLocalDate(), Duration.ZERO);
		}
		return due.size();
	}

	@org.springframework.context.annotation.Bean
	static TaskHandler digestTaskHandler(org.springframework.beans.factory.ObjectProvider<DigestService> digests) {
		return new TaskHandler() {
			@Override
			public String type() {
				return TASK;
			}

			@Override
			public void handle(String payload) {
				digests.getObject().send(UUID.fromString(payload));
			}
		};
	}

}
