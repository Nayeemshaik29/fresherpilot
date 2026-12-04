package in.fresherpilot.extension;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import in.fresherpilot.common.NotFoundException;

/** Flattens the confirmed profile, contact details and latest education into form-field values. */
@Service
class AutofillService {

	record Autofill(String fullName, String email, String phone, String currentCity, String linkedinUrl, String githubUrl,
			String portfolioUrl, String headline, List<String> skills, String degree, String fieldOfStudy, String institution,
			Integer graduationYear, String score) {
	}

	private final JdbcClient jdbc;

	AutofillService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	Autofill get(UUID userId) {
		// Unreviewed (DRAFT) resume data is never typed into an application.
		return jdbc.sql("""
				SELECT coalesce(p.full_name, u.name) AS full_name, u.email, c.phone, c.current_city, c.linkedin_url, c.github_url,
				       c.portfolio_url, p.headline, coalesce(p.skills, '{}') AS skills, e.edu->>'degree' AS degree,
				       e.edu->>'field' AS field, e.edu->>'institution' AS institution, (e.edu->>'endYear')::int AS end_year,
				       e.edu->>'score' AS score
				FROM users u
				LEFT JOIN profiles p ON p.user_id = u.id AND p.status = 'CONFIRMED'
				LEFT JOIN profile_contacts c ON c.user_id = u.id
				LEFT JOIN LATERAL (
				  SELECT edu FROM jsonb_array_elements(p.education) AS edu ORDER BY (edu->>'endYear')::int DESC NULLS LAST LIMIT 1
				) e ON true
				WHERE u.id = ?
				""").param(userId)
			.query((rs, n) -> new Autofill(rs.getString("full_name"), rs.getString("email"), rs.getString("phone"),
					rs.getString("current_city"), rs.getString("linkedin_url"), rs.getString("github_url"), rs.getString("portfolio_url"),
					rs.getString("headline"), List.of((String[]) rs.getArray("skills").getArray()), rs.getString("degree"),
					rs.getString("field"), rs.getString("institution"), (Integer) rs.getObject("end_year"), rs.getString("score")))
			.optional().orElseThrow(() -> new NotFoundException("User not found"));
	}

}
