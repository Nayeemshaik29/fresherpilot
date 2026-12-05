package in.fresherpilot.privacy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.auth.UserGate;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.gmail.GmailConnectService;
import in.fresherpilot.user.UserService;

/**
 * India DPDP Act 2023 rights: consent to a versioned privacy notice, access (export everything we hold), and erasure
 * (hard delete, including Gmail token revocation at Google and cached AI output).
 */
@Service
public class PrivacyService {

	private static final Logger log = LoggerFactory.getLogger(PrivacyService.class);

	private final JdbcClient jdbc;

	private final UserService users;

	private final UserGate gate;

	private final GmailConnectService gmail;

	private final AuditService audit;

	PrivacyService(JdbcClient jdbc, UserService users, UserGate gate, GmailConnectService gmail, AuditService audit) {
		this.jdbc = jdbc;
		this.users = users;
		this.gate = gate;
		this.gmail = gmail;
		this.audit = audit;
	}

	public void accept(UUID userId, String version, boolean adult) {
		if (!UserGate.PRIVACY_VERSION.equals(version)) {
			throw new BadRequestException("privacy_version_mismatch", "The privacy notice has changed. Please read the latest version.");
		}
		if (!adult) {
			throw new BadRequestException("age_required", "NoScamBro is for people aged 18 or older.");
		}
		users.acceptPrivacy(userId, version);
	}

	/** Everything stored about the user, as plain JSON-ready maps. Secrets (tokens, push keys) are not included. */
	@Transactional // not read-only: the export itself is audited
	public Map<String, Object> export(UUID userId) {
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("exportedAt", java.time.Instant.now().toString());
		out.put("privacyNoticeVersion", UserGate.PRIVACY_VERSION);
		out.put("account", one("SELECT id, email, name, avatar_url, created_at, last_login_at, ai_consent_at, privacy_version, privacy_accepted_at FROM users WHERE id = ?", userId));
		out.put("profile", one("""
				SELECT status, full_name, headline, experience_level, skills, target_roles, preferred_cities, projects::text AS projects,
				       education::text AS education, experience::text AS experience, resume_text, parsed_by, created_at, updated_at, confirmed_at
				FROM profiles WHERE user_id = ?""", userId));
		out.put("jobMatches", many("""
				SELECT j.title, j.company, j.location, j.apply_url, m.score, m.matched_skills, m.missing_skills, m.reason, m.ai_reason,
				       m.status, m.matched_at FROM job_matches m JOIN jobs j ON j.id = m.job_id WHERE m.user_id = ? ORDER BY m.score DESC""", userId));
		out.put("contact", one("SELECT phone, current_city, linkedin_url, github_url, portfolio_url, updated_at FROM profile_contacts WHERE user_id = ?", userId));
		out.put("payments", many("SELECT payment_id, amount, currency, status, days, created_at, paid_at FROM payments WHERE user_id = ?", userId));
		out.put("applications", many("SELECT id, company, role, apply_url, stage, source, notes, created_at, stage_changed_at FROM applications WHERE user_id = ?", userId));
		out.put("applicationHistory", many("""
				SELECT e.application_id, e.from_stage, e.to_stage, e.cause, e.created_at FROM application_events e
				JOIN applications a ON a.id = e.application_id WHERE a.user_id = ? ORDER BY e.created_at""", userId));
		out.put("learning", Map.of(
				"roadmaps", many("SELECT roadmap_id, started_at, last_activity_at FROM learning_plans WHERE user_id = ?", userId),
				"completedSteps", many("SELECT roadmap_id, step_id, completed_at FROM learning_progress WHERE user_id = ?", userId),
				"activityDays", many("SELECT day, steps FROM learning_activity WHERE user_id = ? ORDER BY day", userId)));
		out.put("interviews", many("""
				SELECT i.role, i.company, i.created_at, i.finished_at, q.question, q.answer, q.answered_at, i.ai_review::text AS ai_review
				FROM interviews i JOIN interview_questions q ON q.interview_id = i.id WHERE i.user_id = ? ORDER BY i.id, q.position""", userId));
		out.put("gmail", one("SELECT email, scopes, connected_at, last_sync_at FROM gmail_accounts WHERE user_id = ?", userId));
		out.put("jobEmails", many("""
				SELECT from_name, from_email, reply_to, subject, body, received_at, category, company, role, summary, needs_reply,
				       deadline, scam_risk, scam_reasons, status, replied_at FROM inbox_emails WHERE user_id = ? ORDER BY received_at DESC""", userId));
		out.put("notificationSettings", one("SELECT digest_push, digest_email, digest_hour, last_digest_at FROM notification_settings WHERE user_id = ?", userId));
		out.put("pushDevices", many("SELECT substring(endpoint from 'https://([^/]+)') AS push_service, created_at, last_success_at FROM push_subscriptions WHERE user_id = ?", userId));
		out.put("aiUsage", many("SELECT day, requests, tokens FROM llm_usage WHERE user_id = ? ORDER BY day", userId));
		out.put("aiCachedOutputs", many("SELECT purpose, provider, response, created_at FROM llm_cache WHERE user_id = ?", userId));
		out.put("activityLog", many("SELECT action, detail, created_at FROM audit_log WHERE user_id = ? ORDER BY created_at", userId));
		audit.record(userId, "DATA_EXPORTED", null);
		return out;
	}

	/** Hard delete. Every table references users with ON DELETE CASCADE (the audit log keeps rows with user_id NULL). */
	public void delete(UUID userId) {
		try {
			gmail.disconnect(userId); // revokes the Google grant before the token is gone
		}
		catch (RuntimeException e) {
			log.warn("Gmail disconnect during account deletion failed (continuing): {}", e.toString());
		}
		int n = jdbc.sql("DELETE FROM users WHERE id = ?").param(userId).update();
		gate.evict(userId);
		if (n > 0) {
			audit.record(null, "ACCOUNT_DELETED", null);
		}
	}

	private Map<String, Object> one(String sql, UUID userId) {
		return jdbc.sql(sql).param(userId).query().listOfRows().stream().findFirst().map(PrivacyService::clean).orElse(null);
	}

	private List<Map<String, Object>> many(String sql, UUID userId) {
		return jdbc.sql(sql).param(userId).query().listOfRows().stream().map(PrivacyService::clean).toList();
	}

	/** SQL arrays → lists, timestamps → ISO strings, so the export is plain JSON. */
	private static Map<String, Object> clean(Map<String, Object> row) {
		Map<String, Object> out = new LinkedHashMap<>();
		row.forEach((k, v) -> {
			Object val = v;
			try {
				if (v instanceof java.sql.Array a) {
					val = List.of((Object[]) a.getArray());
				}
			}
			catch (java.sql.SQLException e) {
				val = null;
			}
			if (v instanceof java.sql.Timestamp t) {
				val = t.toInstant().toString();
			}
			else if (v instanceof java.sql.Date d) {
				val = d.toLocalDate().toString();
			}
			else if (v instanceof java.util.UUID u) {
				val = u.toString();
			}
			out.put(k, val);
		});
		return out;
	}

}
