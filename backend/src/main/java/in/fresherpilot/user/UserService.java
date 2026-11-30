package in.fresherpilot.user;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.NotFoundException;

@Service
public class UserService {

	private final AppUserRepository users;

	private final AuditService audit;

	private final org.springframework.jdbc.core.simple.JdbcClient jdbc;

	private final in.fresherpilot.auth.UserGate gate;

	UserService(AppUserRepository users, AuditService audit, org.springframework.jdbc.core.simple.JdbcClient jdbc,
			in.fresherpilot.auth.UserGate gate) {
		this.users = users;
		this.audit = audit;
		this.jdbc = jdbc;
		this.gate = gate;
	}

	/** Creates the user on first sign-in, otherwise refreshes name/email/avatar from the identity provider. */
	@Transactional
	public AppUser upsertFromLogin(String subject, String email, String name, String avatarUrl) {
		AppUser user = users.findByGoogleSub(subject).orElseGet(() -> users.save(new AppUser(subject, email)));
		user.refreshFromLogin(email, name, avatarUrl);
		audit.record(user.getId(), "LOGIN", null);
		return user;
	}

	@Transactional(readOnly = true)
	public AppUser get(UUID id) {
		return users.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
	}

	@Transactional
	public void acceptPrivacy(UUID id, String version) {
		jdbc.sql("UPDATE users SET privacy_version = ?, privacy_accepted_at = now() WHERE id = ?").params(version, id).update();
		gate.evict(id);
		audit.record(id, "PRIVACY_ACCEPTED", version);
	}

	/** "Sign out everywhere": every token issued before now stops working. */
	@Transactional
	public void revokeTokens(UUID id) {
		jdbc.sql("UPDATE users SET tokens_valid_after = now() WHERE id = ?").param(id).update();
		gate.evict(id);
		audit.record(id, "TOKENS_REVOKED", null);
	}

	@Transactional(readOnly = true)
	public String privacyVersion(UUID id) {
		return jdbc.sql("SELECT privacy_version FROM users WHERE id = ?").param(id).query(String.class).optional().orElse(null);
	}

	@Transactional
	public void recordAiConsent(UUID id) {
		get(id).recordAiConsent();
	}

}
