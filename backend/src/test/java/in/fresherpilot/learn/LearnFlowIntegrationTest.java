package in.fresherpilot.learn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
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

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "app.auth.dev-login=true")
class LearnFlowIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	LearnService learn;

	@Test
	void skillGapsPointToFreeLearningAndShrinkWhenUserAddsASkill() throws Exception {
		Session s = signInWithProfile();
		mvc.perform(get("/api/skills/gaps").header("Authorization", s.token())).andExpect(jsonPath("$.state").value("NO_MATCHES"));

		// 4 matched jobs: 3 want Docker, 2 want Kafka, all want Java (which the user has).
		matchJob(s.userId(), "j1", List.of("Java", "Docker", "Kafka"));
		matchJob(s.userId(), "j2", List.of("Java", "Docker"));
		matchJob(s.userId(), "j3", List.of("Java", "Docker", "Kafka"));
		long hidden = matchJob(s.userId(), "j4", List.of("Java", "Rust"));
		jdbc.sql("UPDATE job_matches SET status = 'HIDDEN' WHERE job_id = ?").param(hidden).update();
		matchJob(s.userId(), "j5", List.of("Java", "Apache Camel"));

		mvc.perform(get("/api/skills/gaps").header("Authorization", s.token()))
			.andExpect(jsonPath("$.state").value("READY"))
			.andExpect(jsonPath("$.matchedJobs").value(4))
			.andExpect(jsonPath("$.gaps[0].skill").value("Docker"))
			.andExpect(jsonPath("$.gaps[0].jobs").value(3))
			.andExpect(jsonPath("$.gaps[0].percent").value(75))
			.andExpect(jsonPath("$.gaps[0].learn.roadmapId").value("cloud-basics"))
			.andExpect(jsonPath("$.gaps[1].skill").value("Kafka"))
			.andExpect(jsonPath("$.gaps[1].learn.resources[0].url").value("https://kafka.apache.org/quickstart/"))
			.andExpect(jsonPath("$.gaps[?(@.skill == 'Rust')]").isEmpty())
			.andExpect(jsonPath("$.strengths[0].skill").value("Java"))
			.andExpect(jsonPath("$.strengths[0].percent").value(100));

		mvc.perform(post("/api/profile/skills").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skill\":\"docker\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.profile.skills").value(org.hamcrest.Matchers.hasItem("Docker")));
		mvc.perform(get("/api/skills/gaps").header("Authorization", s.token()))
			.andExpect(jsonPath("$.gaps[0].skill").value("Kafka"));
	}

	@Test
	void roadmapProgressTodayTaskAndStreak() throws Exception {
		Session s = signInWithProfile();
		mvc.perform(get("/api/learn/progress").header("Authorization", s.token()))
			.andExpect(jsonPath("$.today").doesNotExist())
			.andExpect(jsonPath("$.streak.current").value(0));

		mvc.perform(post("/api/learn/roadmaps/java-spring-boot/start").header("Authorization", s.token()))
			.andExpect(jsonPath("$.today.roadmapId").value("java-spring-boot"))
			.andExpect(jsonPath("$.today.stepId").value("core-java"))
			.andExpect(jsonPath("$.roadmaps[0].totalSteps").value(6));

		learn.recordActivity(s.userId(), LocalDate.now(LearnService.IST).minusDays(1));
		mvc.perform(put("/api/learn/roadmaps/java-spring-boot/steps/core-java").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
			.andExpect(jsonPath("$.today.stepId").value("first-rest-api"))
			.andExpect(jsonPath("$.roadmaps[0].completedSteps[0]").value("core-java"))
			.andExpect(jsonPath("$.streak.current").value(2))
			.andExpect(jsonPath("$.streak.activeToday").value(true));

		// Completing the same step twice doesn't double-count.
		mvc.perform(put("/api/learn/roadmaps/java-spring-boot/steps/core-java").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"));
		assertThat(jdbc.sql("SELECT steps FROM learning_activity WHERE user_id = ? AND day = ?")
			.params(s.userId(), LocalDate.now(LearnService.IST)).query(Integer.class).single()).isEqualTo(1);

		// Completing a step in a roadmap you never started starts it, and it becomes "today".
		mvc.perform(put("/api/learn/roadmaps/git/steps/basics").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
			.andExpect(jsonPath("$.today.roadmapId").value("git"))
			.andExpect(jsonPath("$.today.stepId").value("github-flow"));

		mvc.perform(put("/api/learn/roadmaps/git/steps/basics").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{\"done\":false}"))
			.andExpect(jsonPath("$.today.stepId").value("basics"));

		mvc.perform(post("/api/learn/roadmaps/nope/start").header("Authorization", s.token())).andExpect(status().isNotFound());
		mvc.perform(put("/api/learn/roadmaps/git/steps/nope").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}")).andExpect(status().isNotFound());
		mvc.perform(put("/api/learn/roadmaps/git/steps/basics").header("Authorization", s.token())
			.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
		mvc.perform(get("/api/learn/progress")).andExpect(status().isUnauthorized());
	}

	record Session(String token, UUID userId) {
	}

	private Session signInWithProfile() throws Exception {
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"learn-" + System.nanoTime() + "@example.com\",\"name\":\"Ravi\",\"acceptPrivacy\":true}"))
			.andReturn().getResponse().getContentAsString();
		String token = "Bearer " + JsonPath.read(body, "$.token");
		mvc.perform(put("/api/profile").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ravi\",\"experienceLevel\":\"FRESHER\",\"skills\":[\"Java\",\"SQL\"]}"))
			.andExpect(status().isOk());
		String me = mvc.perform(get("/api/me").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		return new Session(token, UUID.fromString(JsonPath.read(me, "$.id")));
	}

	private long matchJob(UUID userId, String externalId, List<String> skills) {
		long id = jdbc.sql("""
				INSERT INTO jobs (source, external_id, title, company, apply_url, skills, content_hash)
				VALUES ('test', ?, 'Dev', 'Co', 'https://x.test', ?, 'h') RETURNING id
				""").params(externalId + "-" + userId, skills.toArray(String[]::new)).query(Long.class).single();
		jdbc.sql("INSERT INTO job_matches (user_id, job_id, score, reason) VALUES (?, ?, 0.5, 'r')").params(userId, id).update();
		return id;
	}

}
