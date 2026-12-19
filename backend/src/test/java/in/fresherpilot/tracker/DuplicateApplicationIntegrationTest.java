package in.fresherpilot.tracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

/** Found by the QA sweep: eight parallel "add" calls made eight identical cards. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "app.auth.dev-login=true")
class DuplicateApplicationIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Test
	void sameCardSentTwiceAtOnceIsCreatedOnce() throws Exception {
		String email = "dup-" + UUID.randomUUID() + "@example.com";
		String token = JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"Dup\",\"acceptPrivacy\":true}").with(r -> {
				r.setRemoteAddr("10.7.0.1");
				return r;
			})).andReturn().getResponse().getContentAsString(), "$.token");
		var pool = Executors.newFixedThreadPool(8);
		List<Future<String>> calls = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			Callable<String> c = () -> mvc.perform(post("/api/applications").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"company\":\"RaceCo\",\"role\":\"Dev\",\"stage\":\"APPLIED\"}"))
				.andReturn().getResponse().getContentAsString();
			calls.add(pool.submit(c));
		}
		for (Future<String> f : calls) {
			assertThat((Integer) JsonPath.read(f.get(), "$.id")).isPositive();
		}
		pool.shutdown();
		assertThat(jdbc.sql("SELECT count(*) FROM applications a JOIN users u ON u.id = a.user_id WHERE u.email = ? AND a.company = 'RaceCo'")
			.param(email).query(Integer.class).single()).isEqualTo(1);
		// A different role is a different card.
		mvc.perform(post("/api/applications").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"company\":\"RaceCo\",\"role\":\"Tester\",\"stage\":\"APPLIED\"}")).andReturn();
		assertThat(jdbc.sql("SELECT count(*) FROM applications a JOIN users u ON u.id = a.user_id WHERE u.email = ? AND a.company = 'RaceCo'")
			.param(email).query(Integer.class).single()).isEqualTo(2);
	}

}
