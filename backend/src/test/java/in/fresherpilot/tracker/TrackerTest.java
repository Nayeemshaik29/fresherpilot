package in.fresherpilot.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.gmail.EmailClassifiedEvent;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "app.auth.dev-login=true")
class TrackerTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEventPublisher events;

	@Test
	void stageRulesAndCompanyMatching() {
		assertThat(Stage.APPLIED.autoMoveAllowed(Stage.INTERVIEW)).isTrue();
		assertThat(Stage.INTERVIEW.autoMoveAllowed(Stage.ASSESSMENT)).isFalse(); // never backwards
		assertThat(Stage.INTERVIEW.autoMoveAllowed(Stage.REJECTED)).isTrue();
		assertThat(Stage.OFFER.autoMoveAllowed(Stage.REJECTED)).isFalse();
		assertThat(Stage.REJECTED.autoMoveAllowed(Stage.INTERVIEW)).isFalse();

		assertThat(CompanyNames.normalize("Acme Technologies Pvt. Ltd.")).isEqualTo("acme");
		assertThat(CompanyNames.matches("Acme Technologies Pvt. Ltd.", "Acme Talent Team", null)).isTrue();
		assertThat(CompanyNames.matches("Groww", null, "groww.in")).isTrue();
		assertThat(CompanyNames.matches("Groww", "Paytm Careers", "paytm.com")).isFalse();
		assertThat(CompanyNames.matches("HR", "HR", null)).isFalse(); // too short / generic
	}

	@Test
	void boardFollowsSavedJobsManualMovesAndRecruiterEmails() throws Exception {
		Session s = signIn();
		long jobId = jdbc.sql("""
				INSERT INTO jobs (source, external_id, title, company, location, apply_url, content_hash)
				VALUES ('test', ?, 'SDE 1', 'Acme Technologies', 'Pune', 'https://acme.test/1', 'h') RETURNING id
				""").param("t-" + UUID.randomUUID()).query(Long.class).single();
		jdbc.sql("INSERT INTO job_matches (user_id, job_id, score, reason) VALUES (?, ?, 0.8, 'r')").params(s.id(), jobId).update();

		// Saving a job adds a "Saved" card; un-saving removes it.
		setJob(s, jobId, "SAVED");
		mvc.perform(get("/api/applications").header("Authorization", s.token()))
			.andExpect(jsonPath("$[0].stage").value("SAVED")).andExpect(jsonPath("$[0].company").value("Acme Technologies"))
			.andExpect(jsonPath("$[0].jobId").value(jobId));
		setJob(s, jobId, "NEW");
		mvc.perform(get("/api/applications").header("Authorization", s.token())).andExpect(jsonPath("$.length()").value(0));

		// "I applied" from the job card.
		String created = mvc.perform(post("/api/applications").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"jobId\":" + jobId + ",\"stage\":\"APPLIED\"}")).andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		long appId = ((Number) JsonPath.read(created, "$.id")).longValue();

		// Recruiter emails move it forward…
		email(s, "ASSESSMENT", "Acme Talent", "acme.com", false);
		email(s, "INTERVIEW", "Acme", "acme.com", false);
		// …but never backwards, and scams are ignored.
		email(s, "ASSESSMENT", "Acme", "acme.com", false);
		email(s, "OFFER", "Acme HR", "gmail.com", true);
		mvc.perform(get("/api/applications").header("Authorization", s.token()))
			.andExpect(jsonPath("$[0].stage").value("INTERVIEW"));
		mvc.perform(get("/api/applications/" + appId + "/events").header("Authorization", s.token()))
			.andExpect(jsonPath("$[*].toStage").value(org.hamcrest.Matchers.contains("APPLIED", "ASSESSMENT", "INTERVIEW")))
			.andExpect(jsonPath("$[1].cause").value("email"));

		// A new interview from a company not on the board adds a card.
		email(s, "INTERVIEW", "Zeta Suite", "zeta.tech", false);
		String board = mvc.perform(get("/api/applications").header("Authorization", s.token())).andReturn().getResponse().getContentAsString();
		assertThat((List<String>) JsonPath.read(board, "$[*].company")).contains("Zeta Suite");
		assertThat((List<String>) JsonPath.read(board, "$[?(@.company == 'Zeta Suite')].source")).containsExactly("EMAIL");

		// Users can move cards anywhere, add notes, and delete; a manual card needs company + role.
		mvc.perform(patch("/api/applications/" + appId).header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"stage\":\"OFFER\",\"notes\":\"Offer: 6 LPA\"}"))
			.andExpect(jsonPath("$.stage").value("OFFER")).andExpect(jsonPath("$.notes").value("Offer: 6 LPA"));
		email(s, "REJECTION", "Acme", "acme.com", false);
		mvc.perform(get("/api/applications").header("Authorization", s.token()))
			.andExpect(jsonPath("$[?(@.id == " + appId + ")].stage").value("OFFER"));
		mvc.perform(post("/api/applications").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"company\":\"\",\"role\":\"x\"}")).andExpect(status().isBadRequest());
		mvc.perform(post("/api/applications").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"company\":\"Infosys\",\"role\":\"Systems Engineer\",\"applyUrl\":\"javascript:alert(1)\"}"))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.applyUrl").doesNotExist()).andExpect(jsonPath("$.stage").value("APPLIED"));
		mvc.perform(delete("/api/applications/" + appId).header("Authorization", s.token())).andExpect(status().isNoContent());

		// Other users can't see or touch the card.
		Session other = signIn();
		mvc.perform(patch("/api/applications/" + appId).header("Authorization", other.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"stage\":\"APPLIED\"}")).andExpect(status().isNotFound());
	}

	private void setJob(Session s, long jobId, String status) throws Exception {
		mvc.perform(put("/api/jobs/" + jobId + "/status").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"" + status + "\"}")).andExpect(status().isOk());
	}

	private void email(Session s, String category, String company, String domain, boolean scam) {
		long emailId = jdbc.sql("""
				INSERT INTO inbox_emails (user_id, gmail_id, subject, category) VALUES (?, ?, 'x', ?) RETURNING id
				""").params(s.id(), UUID.randomUUID().toString(), category).query(Long.class).single();
		events.publishEvent(new EmailClassifiedEvent(s.id(), emailId, category, company, null, domain, scam));
	}

	record Session(String token, UUID id) {
	}

	private Session signIn() throws Exception {
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"tr-" + System.nanoTime() + "@example.com\",\"name\":\"Ravi\",\"acceptPrivacy\":true}")).andReturn().getResponse().getContentAsString();
		String token = "Bearer " + JsonPath.read(body, "$.token");
		String me = mvc.perform(get("/api/me").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		return new Session(token, UUID.fromString(JsonPath.read(me, "$.id")));
	}

}
