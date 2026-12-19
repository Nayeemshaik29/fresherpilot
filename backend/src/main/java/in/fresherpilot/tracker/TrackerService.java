package in.fresherpilot.tracker;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.event.EventListener;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.gmail.EmailClassifiedEvent;
import in.fresherpilot.jobs.JobStatusChangedEvent;

/**
 * The Kanban board. Cards come from: saved jobs, "I applied", manual entries, and recruiter emails. Emails only ever
 * move a card forward (Applied → Assessment → Interview → Offer, or → Rejected) and never touch scam emails.
 */
@Service
public class TrackerService {

	static final Map<String, Stage> EMAIL_STAGE = Map.of(
			"APPLICATION_UPDATE", Stage.APPLIED,
			"ASSESSMENT", Stage.ASSESSMENT,
			"INTERVIEW", Stage.INTERVIEW,
			"OFFER", Stage.OFFER,
			"REJECTION", Stage.REJECTED);

	private final JdbcClient jdbc;

	private final AuditService audit;

	TrackerService(JdbcClient jdbc, AuditService audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	public record Application(long id, Long jobId, String company, String role, String applyUrl, Stage stage,
			String source, String notes, Instant createdAt, Instant stageChangedAt) {
	}

	public record Event(Stage fromStage, Stage toStage, String cause, Long emailId, String emailSubject, Instant createdAt) {
	}

	private static final String COLUMNS = "id, job_id, company, role, apply_url, stage, source, notes, created_at, stage_changed_at";

	@Transactional(readOnly = true)
	public List<Application> list(UUID userId) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM applications WHERE user_id = ? ORDER BY stage_changed_at DESC")
			.param(userId).query((rs, n) -> row(rs)).list();
	}

	@Transactional(readOnly = true)
	public List<Event> events(UUID userId, long id) {
		get(userId, id);
		return jdbc.sql("""
				SELECT e.from_stage, e.to_stage, e.cause, e.email_id, i.subject, e.created_at
				FROM application_events e LEFT JOIN inbox_emails i ON i.id = e.email_id
				WHERE e.application_id = ? ORDER BY e.created_at, e.id
				""").param(id)
			.query((rs, n) -> new Event(rs.getString(1) == null ? null : Stage.valueOf(rs.getString(1)), Stage.valueOf(rs.getString(2)),
					rs.getString(3), (Long) rs.getObject(4), rs.getString(5), rs.getTimestamp(6).toInstant()))
			.list();
	}

	@Transactional
	public Application create(UUID userId, Long jobId, String company, String role, String applyUrl, Stage stage, String notes) {
		if (jobId != null) {
			var existing = jdbc.sql("SELECT id FROM applications WHERE user_id = ? AND job_id = ?").params(userId, jobId)
				.query(Long.class).optional();
			if (existing.isPresent()) {
				return move(userId, existing.get(), stage, "user", null);
			}
			record Job(String company, String title, String url) {
			}
			Job job = jdbc.sql("SELECT company, title, apply_url FROM jobs WHERE id = ?").param(jobId)
				.query((rs, n) -> new Job(rs.getString(1), rs.getString(2), rs.getString(3))).optional()
				.orElseThrow(() -> new NotFoundException("Job not found."));
			company = job.company();
			role = job.title();
			applyUrl = job.url();
		}
		if (company == null || company.isBlank() || role == null || role.isBlank()) {
			throw new BadRequestException("validation_failed", "Company and role are required.");
		}
		if (jobId == null) {
			// A double tap, or two tabs, send the same card twice within moments: serialise per user and reuse the first one.
			jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))").param("application:" + userId).query((rs, n) -> 1).single();
			var twin = jdbc.sql("""
					SELECT id FROM applications WHERE user_id = ? AND job_id IS NULL AND stage = ? AND lower(company) = lower(?)
					AND lower(role) = lower(?) AND created_at > now() - interval '10 seconds'""")
				.params(userId, stage.name(), company.strip(), role.strip()).query(Long.class).optional();
			if (twin.isPresent()) {
				return get(userId, twin.get());
			}
		}
		long id = jdbc.sql("""
				INSERT INTO applications (user_id, job_id, company, role, apply_url, stage, source, notes)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
				""").params(userId, jobId, company.strip(), role.strip(), safeUrl(applyUrl), stage.name(), jobId != null ? "JOB" : "MANUAL", notes)
			.query(Long.class).single();
		event(id, null, stage, "user", null);
		audit.record(userId, "TRACKER_ADD", stage + " " + id);
		return get(userId, id);
	}

	/** From the Chrome extension: one card per page URL; "applied" moves an existing Saved card forward, never back. */
	@Transactional
	public Application saveFromPage(UUID userId, String company, String role, String url, boolean applied) {
		var existing = jdbc.sql("SELECT id FROM applications WHERE user_id = ? AND apply_url = ? ORDER BY id LIMIT 1").params(userId, url)
			.query(Long.class).optional();
		if (existing.isEmpty()) {
			return create(userId, null, company, role, url, applied ? Stage.APPLIED : Stage.SAVED, null);
		}
		Application a = get(userId, existing.get());
		return applied && a.stage() == Stage.SAVED ? move(userId, a.id(), Stage.APPLIED, "user", null) : a;
	}

	@Transactional
	public Application update(UUID userId, long id, Stage stage, String notes) {
		Application a = get(userId, id);
		if (notes != null) {
			jdbc.sql("UPDATE applications SET notes = ? WHERE id = ?").params(notes.isBlank() ? null : notes.strip(), id).update();
		}
		return stage != null && stage != a.stage() ? move(userId, id, stage, "user", null) : get(userId, id);
	}

	@Transactional
	public void delete(UUID userId, long id) {
		get(userId, id);
		jdbc.sql("DELETE FROM applications WHERE id = ?").param(id).update();
		audit.record(userId, "TRACKER_DELETE", String.valueOf(id));
	}

	private Application move(UUID userId, long id, Stage to, String cause, Long emailId) {
		Application a = get(userId, id);
		if (a.stage() == to) {
			return a;
		}
		jdbc.sql("UPDATE applications SET stage = ?, stage_changed_at = now() WHERE id = ?").params(to.name(), id).update();
		event(id, a.stage(), to, cause, emailId);
		audit.record(userId, "TRACKER_MOVE", a.stage() + "->" + to + " by " + cause);
		return get(userId, id);
	}

	private void event(long appId, Stage from, Stage to, String cause, Long emailId) {
		jdbc.sql("INSERT INTO application_events (application_id, from_stage, to_stage, cause, email_id) VALUES (?, ?, ?, ?, ?)")
			.params(appId, from == null ? null : from.name(), to.name(), cause, emailId).update();
	}

	Application get(UUID userId, long id) {
		return jdbc.sql("SELECT " + COLUMNS + " FROM applications WHERE id = ? AND user_id = ?").params(id, userId)
			.query((rs, n) -> row(rs)).optional().orElseThrow(() -> new NotFoundException("Application not found."));
	}

	// ------------------------------------------------------------------ automatic updates

	/** Saving a job puts it in "Saved"; un-saving removes it only if the user hasn't moved it on. */
	@EventListener
	@Transactional
	public void onJobStatus(JobStatusChangedEvent e) {
		if ("SAVED".equals(e.status())) {
			boolean exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM applications WHERE user_id = ? AND job_id = ?)")
				.params(e.userId(), e.jobId()).query(Boolean.class).single();
			if (!exists) {
				create(e.userId(), e.jobId(), null, null, null, Stage.SAVED, null);
			}
		}
		else {
			jdbc.sql("DELETE FROM applications WHERE user_id = ? AND job_id = ? AND stage = 'SAVED' AND source = 'JOB'")
				.params(e.userId(), e.jobId()).update();
		}
	}

	/** A classified (non-scam) recruiter email moves the matching card forward, or adds one for interviews/tests/offers. */
	@EventListener
	@Transactional
	public void onEmail(EmailClassifiedEvent e) {
		Stage target = EMAIL_STAGE.get(e.category());
		if (target == null || e.scam()) {
			return;
		}
		Optional<Application> match = list(e.userId()).stream()
			.filter(a -> CompanyNames.matches(a.company(), e.company(), e.senderDomain()))
			.filter(a -> a.stage() != Stage.OFFER && a.stage() != Stage.REJECTED)
			.findFirst();
		if (match.isPresent()) {
			if (match.get().stage().autoMoveAllowed(target)) {
				move(e.userId(), match.get().id(), target, "email", e.emailId());
			}
			return;
		}
		if ((target == Stage.ASSESSMENT || target == Stage.INTERVIEW || target == Stage.OFFER)
				&& CompanyNames.normalize(e.company()).length() >= 2) {
			long id = jdbc.sql("""
					INSERT INTO applications (user_id, company, role, stage, source) VALUES (?, ?, ?, ?, 'EMAIL') RETURNING id
					""").params(e.userId(), e.company().strip(), e.role() == null || e.role().isBlank() ? "Role not mentioned" : e.role().strip(),
					target.name()).query(Long.class).single();
			event(id, null, target, "email", e.emailId());
			audit.record(e.userId(), "TRACKER_ADD", target + " " + id + " by email");
		}
	}

	private static String safeUrl(String url) {
		return url != null && (url.startsWith("https://") || url.startsWith("http://")) && url.length() <= 1000 ? url : null;
	}

	private static Application row(ResultSet rs) throws SQLException {
		return new Application(rs.getLong("id"), (Long) rs.getObject("job_id"), rs.getString("company"), rs.getString("role"),
				rs.getString("apply_url"), Stage.valueOf(rs.getString("stage")), rs.getString("source"), rs.getString("notes"),
				rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("stage_changed_at").toInstant());
	}

}
