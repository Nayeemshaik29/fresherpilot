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

	UserService(AppUserRepository users, AuditService audit) {
		this.users = users;
		this.audit = audit;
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
	public void recordAiConsent(UUID id) {
		get(id).recordAiConsent();
	}

}
