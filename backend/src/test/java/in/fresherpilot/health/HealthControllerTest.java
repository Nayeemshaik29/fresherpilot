package in.fresherpilot.health;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Controller slice only; security rules for /api/health are covered by ProfileFlowIntegrationTest. */
@WebMvcTest(HealthController.class)
@AutoConfigureMockMvc(addFilters = false)
@TestPropertySource(properties = "app.version=test")
class HealthControllerTest {

	@Autowired
	MockMvc mvc;

	@Test
	void returnsUpWithVersion() throws Exception {
		mvc.perform(get("/api/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"))
			.andExpect(jsonPath("$.version").value("test"));
	}

	/** Framework HTTP errors keep their status instead of becoming a 500 (which would also page Sentry). */
	@Test
	void wrongMethodIs405NotServerError() throws Exception {
		mvc.perform(delete("/api/health"))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(jsonPath("$.code").value("method_not_allowed"));
	}

}
