package in.fresherpilot.companies;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.jobs.JobIngestionService;
import in.fresherpilot.jobs.JobSource;
import in.fresherpilot.jobs.RawJob;

/** Two daily checks of one company board: new openings are flagged, closed ones disappear, contacts are collected. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ TestcontainersConfiguration.class, CompanyFlowIntegrationTest.Fakes.class })
@TestPropertySource(properties = "app.auth.dev-login=true")
class CompanyFlowIntegrationTest {

	static final List<RawJob> BOARD = new ArrayList<>();

	@TestConfiguration
	static class Fakes {

		@Bean
		JobSource fakeBoard() {
			return new JobSource() {
				@Override
				public String id() {
					return "lever";
				}

				@Override
				public boolean enabled() {
					return true;
				}

				@Override
				public List<RawJob> fetch() {
					return List.copyOf(BOARD);
				}
			};
		}

	}

	@Autowired
	MockMvc mvc;

	@Autowired
	JobIngestionService ingestion;

	@Autowired
	JdbcClient jdbc;

	private static RawJob job(String id, String title) {
		return new RawJob("meesho:" + id, title, "Meesho Inc", "Bengaluru, India", false, null, "https://jobs.lever.co/meesho/" + id,
				"<p>Java role. " + "Long text. ".repeat(900) + "</p><p>Send your resume to careers@meesho.com</p>", null, Instant.now());
	}

	@Test
	void dailyCheck() throws Exception {
		mvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
		String token = "Bearer " + JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"co@example.com\",\"name\":\"Asha\",\"acceptPrivacy\":true}")).andReturn().getResponse().getContentAsString(), "$.token");

		BOARD.addAll(List.of(job("1", "Software Engineer Intern"), job("2", "Senior Engineer")));
		ingestion.ingestAll();
		// The first import of a board is the baseline, not "new today".
		mvc.perform(get("/api/companies").header("Authorization", token)).andExpect(status().isOk())
			.andExpect(jsonPath("$.newToday").value(0)).andExpect(jsonPath("$.openings").value(2))
			.andExpect(jsonPath("$.items[0].id").value("meesho")).andExpect(jsonPath("$.items[0].fresher").value(1))
			.andExpect(jsonPath("$.items[0].hasContacts").value(true));

		jdbc.sql("UPDATE jobs SET first_seen_at = now() - interval '1 day', last_seen_at = now() - interval '1 day'").update();
		BOARD.clear();
		BOARD.addAll(List.of(job("1", "Software Engineer Intern"), job("3", "Graduate Engineer Trainee")));
		ingestion.ingestAll();

		mvc.perform(get("/api/companies/meesho").header("Authorization", token)).andExpect(status().isOk())
			.andExpect(jsonPath("$.company.name").value("Meesho")).andExpect(jsonPath("$.company.newToday").value(1))
			.andExpect(jsonPath("$.openings.length()").value(2))
			.andExpect(jsonPath("$.openings[0].title").value("Graduate Engineer Trainee")).andExpect(jsonPath("$.openings[0].isNew").value(true))
			.andExpect(jsonPath("$.openings[1].isNew").value(false))
			.andExpect(jsonPath("$.contacts[0].email").value("careers@meesho.com")).andExpect(jsonPath("$.contacts[0].purpose").value("APPLY"))
			.andExpect(jsonPath("$.contacts[0].sourceUrl").value(org.hamcrest.Matchers.startsWith("https://jobs.lever.co/meesho/")))
			.andExpect(jsonPath("$.referral.searches[0].who").value("TEAM"));

		mvc.perform(get("/api/companies/wipro").header("Authorization", token)).andExpect(jsonPath("$.company.live").value(false))
			.andExpect(jsonPath("$.openings").isEmpty()).andExpect(jsonPath("$.contacts[0].purpose").value("VERIFY"));
		mvc.perform(get("/api/companies/nope").header("Authorization", token)).andExpect(status().isNotFound());
	}

}
