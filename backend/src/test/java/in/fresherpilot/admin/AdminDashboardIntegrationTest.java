package in.fresherpilot.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;

/** The owner's dashboard works with no UPI id set; anyone else gets 404; no resume or email content leaves the server. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.billing.admin-emails=Boss@Example.com" })
class AdminDashboardIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Test
	void strangersGetNotFound() throws Exception {
		String me = signIn("stranger-" + UUID.randomUUID() + "@example.com", "Stranger");
		mvc.perform(as(me, get("/api/admin/overview"))).andExpect(status().isNotFound());
		mvc.perform(as(me, get("/api/admin/users"))).andExpect(status().isNotFound());
		mvc.perform(get("/api/admin/overview")).andExpect(status().isUnauthorized());
	}

	@Test
	void ownerSeesUsersCitiesApplicationsAndTime() throws Exception {
		String email = "asha-" + UUID.randomUUID() + "@example.com";
		String asha = signIn(email, "Asha Rao");
		UUID id = jdbc.sql("SELECT id FROM users WHERE email = ?").param(email).query(UUID.class).single();
		// Signing in and calling the API leaves a usage row for today (IST).
		mvc.perform(as(asha, get("/api/me"))).andExpect(status().isOk());
		assertThat(jdbc.sql("SELECT count(*) FROM usage_days WHERE user_id = ?").param(id).query(Integer.class).single()).isEqualTo(1);
		jdbc.sql("UPDATE usage_days SET first_seen = now() - interval '1 hour', last_seen = now() - interval '2 minutes', active_seconds = 600 WHERE user_id = ?").param(id).update();
		jdbc.sql("INSERT INTO profile_contacts (user_id, current_city) VALUES (?, ' hyderabad ')").param(id).update();
		jdbc.sql("INSERT INTO applications (user_id, company, role, stage, source, notes) VALUES (?, 'Acme', 'Java Developer', 'APPLIED', 'JOB', 'private note')").param(id).update();
		jdbc.sql("INSERT INTO applications (user_id, company, role, stage, source) VALUES (?, 'Globex', 'QA', 'SAVED', 'JOB')").param(id).update();
		jdbc.sql("INSERT INTO profiles (user_id, status, full_name, resume_text, skills, target_roles, preferred_cities, projects, education, experience) "
				+ "VALUES (?, 'CONFIRMED', 'Asha Rao', 'SECRET RESUME TEXT', '{}', '{}', '{}', '[]'::jsonb, '[]'::jsonb, '[]'::jsonb)").param(id).update();
		String boss = signIn("boss@example.com", "The Boss");

		String overview = mvc.perform(as(boss, get("/api/admin/overview"))).andExpect(status().isOk())
			.andExpect(jsonPath("$.totals.users").isNumber()).andExpect(jsonPath("$.days.length()").value(30))
			.andExpect(jsonPath("$.activeDaysSpread.length()").value(5)).andExpect(jsonPath("$.cities[?(@.label=='Hyderabad')].count").isNotEmpty())
			.andExpect(jsonPath("$.topCompanies[?(@.label=='Acme')].count").isNotEmpty())
			.andExpect(jsonPath("$.recentApplications[?(@.company=='Acme')].name").value("Asha Rao"))
			.andReturn().getResponse().getContentAsString();
		// Saved-only jobs are not "applied".
		assertThat(overview).doesNotContain("Globex").doesNotContain("SECRET RESUME TEXT").doesNotContain("private note");

		String list = mvc.perform(as(boss, get("/api/admin/users"))).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.email=='" + email + "')].name").value("Asha Rao"))
			.andExpect(jsonPath("$[?(@.email=='" + email + "')].city").value("Hyderabad"))
			.andExpect(jsonPath("$[?(@.email=='" + email + "')].minutes").value(10))
			.andExpect(jsonPath("$[?(@.email=='" + email + "')].applications").value(2))
			.andExpect(jsonPath("$[?(@.email=='" + email + "')].applied").value(1)).andReturn().getResponse().getContentAsString();
		assertThat(list).doesNotContain("SECRET RESUME TEXT").doesNotContain("phone");

		String detail = mvc.perform(as(boss, get("/api/admin/users/" + id))).andExpect(status().isOk())
			.andExpect(jsonPath("$.user.email").value(email)).andExpect(jsonPath("$.applications.length()").value(2))
			.andExpect(jsonPath("$.usage[0].minutes").value(10)).andReturn().getResponse().getContentAsString();
		assertThat(detail).doesNotContain("SECRET RESUME TEXT").doesNotContain("private note");
		mvc.perform(as(boss, get("/api/admin/users/" + UUID.randomUUID()))).andExpect(status().isNotFound());
	}

	private String signIn(String email, String name) throws Exception {
		return JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"" + name + "\",\"acceptPrivacy\":true}").with(r -> {
				r.setRemoteAddr("10.9." + (int) (Math.random() * 200) + ".1");
				return r;
			})).andReturn().getResponse().getContentAsString(), "$.token");
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
		return req.header("Authorization", "Bearer " + token);
	}

}
