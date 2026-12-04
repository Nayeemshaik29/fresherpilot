package in.fresherpilot.extension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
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

/** The extension token fills forms and saves jobs, and is useless for everything else. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.dev-login=true")
class ExtensionFlowIntegrationTest {

	private static final String EXTENSION_ORIGIN = "chrome-extension://abcdefghijklmnopabcdefghijklmnop";

	@Autowired
	MockMvc mvc;

	String app;

	String ext;

	String email;

	@BeforeEach
	void connect() throws Exception {
		email = "ext-" + UUID.randomUUID() + "@example.com";
		app = token(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"Asha Rao\",\"acceptPrivacy\":true}")
			// Own address: dev-login allows 10/minute per IP, and test classes share one running context.
			.with(r -> {
				r.setRemoteAddr("10.8.0.1");
				return r;
			}));
		ext = token(as(app, post("/api/me/extension-token")));
	}

	@Test
	void tokensAreNotInterchangeable() throws Exception {
		for (String path : new String[] { "/api/me", "/api/profile", "/api/profile/contact", "/api/applications", "/api/me/export", "/api/inbox" }) {
			mvc.perform(as(ext, get(path))).andExpect(status().isForbidden());
		}
		mvc.perform(as(ext, delete("/api/me")).contentType(MediaType.APPLICATION_JSON).content("{\"confirm\":\"DELETE\"}"))
			.andExpect(status().isForbidden());
		mvc.perform(as(ext, post("/api/me/extension-token"))).andExpect(status().isForbidden());
		mvc.perform(as(app, get("/api/extension/autofill"))).andExpect(status().isForbidden());
		mvc.perform(get("/api/extension/autofill")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
	}

	@Test
	void autofillCombinesContactConfirmedProfileAndLatestEducation() throws Exception {
		mvc.perform(as(ext, get("/api/extension/autofill"))).andExpect(status().isOk())
			.andExpect(jsonPath("$.fullName").value("Asha Rao")).andExpect(jsonPath("$.email").value(email))
			.andExpect(jsonPath("$.phone").isEmpty()).andExpect(jsonPath("$.skills").isEmpty());

		mvc.perform(as(app, put("/api/profile/contact")).contentType(MediaType.APPLICATION_JSON).content("""
				{"phone":"+91 98765 43210","currentCity":"Hyderabad","linkedinUrl":"https://www.linkedin.com/in/asha","githubUrl":"","portfolioUrl":null}"""))
			.andExpect(status().isOk()).andExpect(jsonPath("$.githubUrl").isEmpty());
		mvc.perform(as(app, put("/api/profile")).contentType(MediaType.APPLICATION_JSON).content("""
				{"fullName":"Asha R Rao","headline":"Java fresher","experienceLevel":"FRESHER","skills":["Java"],"targetRoles":[],
				 "preferredCities":[],"projects":[],"experience":[],"education":[
				 {"degree":"Intermediate","field":"MPC","institution":"Narayana","startYear":2019,"endYear":2021,"score":"95%"},
				 {"degree":"B.Tech","field":"CSE","institution":"JNTU","startYear":2021,"endYear":2025,"score":"8.1"}]}"""))
			.andExpect(status().isOk());

		mvc.perform(as(ext, get("/api/extension/autofill"))).andExpect(status().isOk())
			.andExpect(jsonPath("$.fullName").value("Asha R Rao")).andExpect(jsonPath("$.phone").value("+91 98765 43210"))
			.andExpect(jsonPath("$.currentCity").value("Hyderabad")).andExpect(jsonPath("$.degree").value("B.Tech"))
			.andExpect(jsonPath("$.graduationYear").value(2025)).andExpect(jsonPath("$.skills[0]").value("Java"));
		// DPDP: contact details are in the export.
		mvc.perform(as(app, get("/api/me/export"))).andExpect(jsonPath("$.contact.phone").value("+91 98765 43210"));
	}

	@Test
	void contactRejectsUnsafeValues() throws Exception {
		for (String bad : new String[] { "{\"phone\":\"call me\"}", "{\"linkedinUrl\":\"javascript:alert(1)\"}", "{\"githubUrl\":\"http://x.com\"}" }) {
			mvc.perform(as(app, put("/api/profile/contact")).contentType(MediaType.APPLICATION_JSON).content(bad))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("validation_failed"));
		}
	}

	@Test
	void savingTheSamePageTwiceKeepsOneCardAndMovesItForwardOnly() throws Exception {
		mvc.perform(save(false)).andExpect(status().isCreated()).andExpect(jsonPath("$.stage").value("SAVED"));
		mvc.perform(save(true)).andExpect(jsonPath("$.stage").value("APPLIED"));
		mvc.perform(save(false)).andExpect(jsonPath("$.stage").value("APPLIED"));
		String board = mvc.perform(as(app, get("/api/applications"))).andReturn().getResponse().getContentAsString();
		assertThat(board.split("https://jobs.example.com/1", -1)).hasSize(2);
	}

	@Test
	void signOutEverywhereAlsoRevokesTheExtension() throws Exception {
		Thread.sleep(1100); // JWT iat has one-second resolution
		mvc.perform(as(app, post("/api/me/sign-out-everywhere"))).andExpect(status().is2xxSuccessful());
		mvc.perform(as(ext, get("/api/extension/autofill"))).andExpect(status().isUnauthorized());
	}

	@Test
	void onlyTheExtensionApiAcceptsExtensionOrigins() throws Exception {
		mvc.perform(options("/api/extension/autofill").header("Origin", EXTENSION_ORIGIN)
			.header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "authorization"))
			.andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", EXTENSION_ORIGIN))
			.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
		mvc.perform(options("/api/me").header("Origin", EXTENSION_ORIGIN).header("Access-Control-Request-Method", "GET"))
			.andExpect(status().isForbidden());
		mvc.perform(options("/api/extension/autofill").header("Origin", "https://evil.example")
			.header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
	}

	private MockHttpServletRequestBuilder save(boolean applied) {
		return as(ext, post("/api/extension/applications")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"company\":\"Acme\",\"role\":\"Java Developer\",\"url\":\"https://jobs.example.com/1\",\"applied\":" + applied + "}");
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
		return req.header("Authorization", "Bearer " + token);
	}

	private String token(MockHttpServletRequestBuilder req) throws Exception {
		return JsonPath.read(mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");
	}

}
