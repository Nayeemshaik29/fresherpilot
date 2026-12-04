package in.fresherpilot.profile;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.fresherpilot.audit.AuditService;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Optional contact details used to fill job applications. Never parsed from the resume, never sent to an LLM. */
@Service
public class ContactService {

	private static final String URL = "^(https://\\S+)?$";

	private static final String URL_MESSAGE = "must start with https://";

	public record Contact(
			@Pattern(regexp = "^(\\+?[0-9][0-9 ()-]{6,18})?$", message = "must be a valid phone number") String phone,
			@Size(max = 60) String currentCity,
			@Size(max = 300) @Pattern(regexp = URL, message = URL_MESSAGE) String linkedinUrl,
			@Size(max = 300) @Pattern(regexp = URL, message = URL_MESSAGE) String githubUrl,
			@Size(max = 300) @Pattern(regexp = URL, message = URL_MESSAGE) String portfolioUrl) {
	}

	private static final Contact EMPTY = new Contact(null, null, null, null, null);

	private final JdbcClient jdbc;

	private final AuditService audit;

	ContactService(JdbcClient jdbc, AuditService audit) {
		this.jdbc = jdbc;
		this.audit = audit;
	}

	public Contact get(UUID userId) {
		return jdbc.sql("SELECT phone, current_city, linkedin_url, github_url, portfolio_url FROM profile_contacts WHERE user_id = ?")
			.param(userId)
			.query((rs, n) -> new Contact(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)))
			.optional().orElse(EMPTY);
	}

	@Transactional
	public Contact save(UUID userId, Contact c) {
		jdbc.sql("""
				INSERT INTO profile_contacts (user_id, phone, current_city, linkedin_url, github_url, portfolio_url)
				VALUES (?, ?, ?, ?, ?, ?)
				ON CONFLICT (user_id) DO UPDATE SET phone = EXCLUDED.phone, current_city = EXCLUDED.current_city,
				  linkedin_url = EXCLUDED.linkedin_url, github_url = EXCLUDED.github_url,
				  portfolio_url = EXCLUDED.portfolio_url, updated_at = now()
				""").params(userId, clean(c.phone()), clean(c.currentCity()), clean(c.linkedinUrl()), clean(c.githubUrl()), clean(c.portfolioUrl()))
			.update();
		audit.record(userId, "CONTACT_UPDATED", null);
		return get(userId);
	}

	private static String clean(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

}
