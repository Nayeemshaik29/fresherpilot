package in.fresherpilot.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;

/** Found by the QA sweep: odd input must give a clean 4xx, never a 500. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "app.auth.dev-login=true")
class BadInputIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Test
	void idsThatAreNotNumbersAreBadRequests() throws Exception {
		String me = signIn();
		mvc.perform(as(me, get("/api/jobs/abc"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("bad_request"));
		mvc.perform(as(me, get("/api/inbox/abc"))).andExpect(status().isBadRequest());
		mvc.perform(as(me, get("/api/interviews/abc"))).andExpect(status().isBadRequest());
		mvc.perform(as(me, patch("/api/applications/abc"), "{\"stage\":\"APPLIED\"}")).andExpect(status().isBadRequest());
		mvc.perform(as(me, patch("/api/applications/99999999999999999999"), "{\"stage\":\"APPLIED\"}")).andExpect(status().isBadRequest());
		mvc.perform(as(me, delete("/api/applications/abc"))).andExpect(status().isBadRequest());
		// A well-formed id that does not exist is still "not found".
		mvc.perform(as(me, get("/api/jobs/99999999"))).andExpect(status().isNotFound());
	}

	@Test
	void nulCharactersAreRejectedNotCrashed() throws Exception {
		String me = signIn();
		String base = "\"experienceLevel\":\"FRESHER\",\"skills\":[],\"targetRoles\":[],\"preferredCities\":[],\"projects\":[],\"education\":[],\"experience\":[]";
		mvc.perform(as(me, put("/api/profile"), "{\"fullName\":\"Asha\\u0000\"," + base + "}")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("bad_text"));
		mvc.perform(as(me, post("/api/applications"), "{\"company\":\"a\\u0000b\",\"role\":\"r\"}")).andExpect(status().isBadRequest());
		mvc.perform(as(me, post("/api/applications"), "{\"company\":\"c\",\"role\":\"r\",\"notes\":\"x\\u0000y\"}")).andExpect(status().isBadRequest());
		mvc.perform(as(me, put("/api/profile/contact"), "{\"currentCity\":\"Hyd\\u0000\"}")).andExpect(status().isBadRequest());
		// Normal text, including other scripts and emoji, still saves.
		mvc.perform(as(me, put("/api/profile"), "{\"fullName\":\"अशा 😀\"," + base + "}")).andExpect(status().isOk());
	}

	private String signIn() throws Exception {
		return JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"bad-" + UUID.randomUUID() + "@example.com\",\"name\":\"Bad Input\",\"acceptPrivacy\":true}").with(r -> {
				r.setRemoteAddr("10.8." + (int) (Math.random() * 200) + ".1");
				return r;
			})).andReturn().getResponse().getContentAsString(), "$.token");
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
		return req.header("Authorization", "Bearer " + token);
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req, String body) {
		return as(token, req).contentType(MediaType.APPLICATION_JSON).content(body);
	}

}
