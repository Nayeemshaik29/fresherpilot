package in.fresherpilot.privacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.auth.UserGate;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "app.auth.dev-login=true")
class PrivacyAndHardeningTest {

	static final String PROFILE = "{\"fullName\":\"Ravi\",\"experienceLevel\":\"FRESHER\",\"skills\":[\"Java\"]}";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Test
	void nothingIsProcessedBeforeConsentAndConsentNeedsAdultAndCurrentVersion() throws Exception {
		Session s = signIn(false);
		mvc.perform(get("/api/me").header("Authorization", s.token()))
			.andExpect(jsonPath("$.consentRequired").value(true))
			.andExpect(jsonPath("$.privacyVersion").value(UserGate.PRIVACY_VERSION));
		mvc.perform(put("/api/profile").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content(PROFILE))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("privacy_consent_required"));
		mvc.perform(get("/api/jobs/feed").header("Authorization", s.token())).andExpect(status().isForbidden());

		consent(s, "2020-01-01", true).andExpect(jsonPath("$.code").value("privacy_version_mismatch"));
		consent(s, UserGate.PRIVACY_VERSION, false).andExpect(jsonPath("$.code").value("age_required"));
		consent(s, UserGate.PRIVACY_VERSION, true).andExpect(status().isNoContent());

		mvc.perform(get("/api/me").header("Authorization", s.token())).andExpect(jsonPath("$.consentRequired").value(false));
		mvc.perform(put("/api/profile").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content(PROFILE))
			.andExpect(status().isOk());
	}

	@Test
	void exportContainsTheUsersDataButNoSecrets() throws Exception {
		Session s = signIn(true);
		mvc.perform(put("/api/profile").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content(PROFILE));
		jdbc.sql("INSERT INTO gmail_accounts (user_id, email, refresh_token_enc, scopes) VALUES (?, 'r@gmail.com', 'v1:SECRET-CIPHERTEXT', 's')")
			.param(s.id()).update();
		jdbc.sql("INSERT INTO push_subscriptions (user_id, endpoint, p256dh, auth) VALUES (?, ?, 'P256DH-KEY', 'AUTH-KEY')")
			.params(s.id(), "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID()).update();
		String body = mvc.perform(get("/api/me/export").header("Authorization", s.token()))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"fresherpilot-data-")))
			.andExpect(header().string("Cache-Control", "no-store"))
			.andExpect(jsonPath("$.account.email").exists())
			.andExpect(jsonPath("$.profile.full_name").value("Ravi"))
			.andExpect(jsonPath("$.profile.skills[0]").value("Java"))
			.andExpect(jsonPath("$.gmail.email").value("r@gmail.com"))
			.andExpect(jsonPath("$.pushDevices[0].push_service").value("fcm.googleapis.com"))
			.andReturn().getResponse().getContentAsString();
		assertThat(body).doesNotContain("SECRET-CIPHERTEXT", "P256DH-KEY", "AUTH-KEY", "refresh_token");
		assertThat((java.util.List<String>) JsonPath.read(body, "$.activityLog[*].action")).contains("LOGIN", "PRIVACY_ACCEPTED");
	}

	@Test
	void deleteIsPermanentAndKillsTheToken() throws Exception {
		Session s = signIn(true);
		mvc.perform(put("/api/profile").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content(PROFILE));
		jdbc.sql("INSERT INTO llm_cache (cache_key, purpose, response, provider, user_id) VALUES (?, 'x', 'ai output about Ravi', 'gemini', ?)")
			.params(UUID.randomUUID().toString().substring(0, 32), s.id()).update();
		mvc.perform(delete("/api/me").header("Authorization", s.token())).andExpect(jsonPath("$.code").value("confirm_required"));
		mvc.perform(delete("/api/me").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content("{\"confirm\":\"DELETE\"}"))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/me").header("Authorization", s.token())).andExpect(status().isUnauthorized());
		for (String table : new String[] { "users WHERE id", "profiles WHERE user_id", "llm_cache WHERE user_id", "audit_log WHERE user_id" }) {
			assertThat(jdbc.sql("SELECT count(*) FROM " + table + " = ?").param(s.id()).query(Integer.class).single()).as(table).isZero();
		}
	}

	@Test
	void signOutEverywhereRevokesOlderTokens() throws Exception {
		Session s = signIn(true);
		Thread.sleep(1100); // JWT iat has 1-second precision
		mvc.perform(post("/api/me/sign-out-everywhere").header("Authorization", s.token())).andExpect(status().isNoContent());
		mvc.perform(get("/api/me").header("Authorization", s.token())).andExpect(status().isUnauthorized());
		Thread.sleep(1100);
		Session again = login(s.email(), false);
		mvc.perform(get("/api/me").header("Authorization", again.token())).andExpect(status().isOk());
	}

	@Test
	void rateLimitsBodyCapAndSecurityHeaders() throws Exception {
		Session s = signIn(true);
		for (int i = 0; i < 5; i++) {
			mvc.perform(get("/api/me/export").header("Authorization", s.token())).andExpect(status().isOk());
		}
		mvc.perform(get("/api/me/export").header("Authorization", s.token()))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("rate_limited"))
			.andExpect(header().exists("Retry-After"));

		String huge = "{\"fullName\":\"" + "x".repeat(300 * 1024) + "\"}";
		mvc.perform(put("/api/profile").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON).content(huge))
			.andExpect(status().isPayloadTooLarge());

		mvc.perform(get("/api/health"))
			.andExpect(header().string("Referrer-Policy", "no-referrer"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string("X-Frame-Options", "DENY"))
			.andExpect(header().string("Permissions-Policy", org.hamcrest.Matchers.containsString("camera=()")))
			.andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));
	}

	private org.springframework.test.web.servlet.ResultActions consent(Session s, String version, boolean adult) throws Exception {
		return mvc.perform(post("/api/me/consent").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"version\":\"" + version + "\",\"adult\":" + adult + "}"));
	}

	record Session(String token, UUID id, String email) {
	}

	private Session signIn(boolean acceptPrivacy) throws Exception {
		return login("pv-" + System.nanoTime() + "@example.com", acceptPrivacy);
	}

	private Session login(String email, boolean acceptPrivacy) throws Exception {
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"Ravi\",\"acceptPrivacy\":" + acceptPrivacy + "}"))
			.andReturn().getResponse().getContentAsString();
		String token = "Bearer " + JsonPath.read(body, "$.token");
		String me = mvc.perform(get("/api/me").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		return new Session(token, UUID.fromString(JsonPath.read(me, "$.id")), email);
	}

}
