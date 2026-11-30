package in.fresherpilot.gmail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.audit.AuditService;
import in.fresherpilot.llm.FallbackLlmClient;
import in.fresherpilot.queue.TaskWorker;

/** Connect → sync → classify/scam → draft → approve-to-send → disconnect, with Google fully mocked. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.auth.google.client-id=test-client",
		"app.auth.google.client-secret=test-secret", "app.auth.frontend-url=http://app.test",
		"app.security.token-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=" })
class GmailFlowIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TaskWorker worker;

	@Autowired
	AuditService audit;

	@MockitoBean
	GmailApi gmail;

	@MockitoBean
	DomainAgeLookup domainAge;

	@MockitoBean
	FallbackLlmClient llm; // available() = false → keyword classification and template drafts

	@Test
	void fullInboxFlow() throws Exception {
		when(domainAge.ageDays(anyString())).thenReturn(Optional.empty());
		String token = signIn();
		mvc.perform(get("/api/gmail/status").header("Authorization", token))
			.andExpect(jsonPath("$.available").value(true)).andExpect(jsonPath("$.connected").value(false));

		// --- connect: PKCE + one-time state
		String url = JsonPath.read(mvc.perform(post("/api/gmail/connect").header("Authorization", token))
			.andReturn().getResponse().getContentAsString(), "$.url");
		var q = UriComponentsBuilder.fromUri(URI.create(url)).build().getQueryParams();
		assertThat(q.getFirst("code_challenge_method")).isEqualTo("S256");
		assertThat(java.net.URLDecoder.decode(q.getFirst("scope"), StandardCharsets.UTF_8))
			.contains(GmailApi.SCOPE_READ, GmailApi.SCOPE_COMPOSE).doesNotContain("gmail.modify", "mail.google.com");
		assertThat(q.getFirst("access_type")).isEqualTo("offline");
		String state = q.getFirst("state");

		mvc.perform(get("/api/gmail/oauth/callback").param("code", "c").param("state", "forged"))
			.andExpect(header().string("Location", "http://app.test/inbox?gmail=expired"));

		// User unticked the compose permission on Google's consent screen.
		when(gmail.exchangeCode(eq("c"), anyString(), anyString())).thenReturn(new GmailApi.Tokens("at", "rt-1", GmailApi.SCOPE_READ));
		mvc.perform(get("/api/gmail/oauth/callback").param("code", "c").param("state", state))
			.andExpect(header().string("Location", "http://app.test/inbox?gmail=missing_scopes"));
		verify(gmail).revoke("rt-1");
		// State is one-time.
		mvc.perform(get("/api/gmail/oauth/callback").param("code", "c").param("state", state))
			.andExpect(header().string("Location", "http://app.test/inbox?gmail=expired"));

		String url2 = JsonPath.read(mvc.perform(post("/api/gmail/connect").header("Authorization", token))
			.andReturn().getResponse().getContentAsString(), "$.url");
		String state2 = UriComponentsBuilder.fromUri(URI.create(url2)).build().getQueryParams().getFirst("state");
		when(gmail.exchangeCode(eq("c2"), anyString(), anyString()))
			.thenReturn(new GmailApi.Tokens("at", "1//secret-refresh", GmailApi.SCOPE_READ + " " + GmailApi.SCOPE_COMPOSE));
		when(gmail.profileEmail("at")).thenReturn("ravi@gmail.com");
		when(gmail.refreshAccessToken("1//secret-refresh")).thenReturn("at2");
		mvc.perform(get("/api/gmail/oauth/callback").param("code", "c2").param("state", state2))
			.andExpect(header().string("Location", "http://app.test/inbox?gmail=connected"));
		String stored = jdbc.sql("SELECT refresh_token_enc FROM gmail_accounts").query(String.class).single();
		assertThat(stored).startsWith("v1:").doesNotContain("secret-refresh");

		// --- sync: 5 messages, 1 personal
		when(gmail.listMessages(eq("at2"), anyString(), anyInt())).thenReturn(List.of(ref("interview"), ref("scam"), ref("mom"),
				ref("rejection"), ref("risky")));
		when(gmail.getMessage("at2", "interview")).thenReturn(msg("interview", "Acme Talent <talent@acme.com>", null,
				"Interview for SDE 1", "Hi Ravi, we'd like to schedule an interview for the SDE 1 role. Please share your availability."));
		when(gmail.getMessage("at2", "scam")).thenReturn(msg("scam", "TCS HR <tcs.hr.jobs@gmail.com>", null, "Offer letter",
				"You are selected without interview. Pay refundable security deposit of Rs 3,000 via UPI. WhatsApp 9876543210."));
		when(gmail.getMessage("at2", "mom")).thenReturn(msg("mom", "Mom <mom@gmail.com>", null, "Dinner", "Come home early."));
		when(gmail.getMessage("at2", "rejection")).thenReturn(msg("rejection", "Beta <jobs@beta.io>", null, "Your application",
				"Unfortunately we have decided to move forward with other candidates."));
		when(gmail.getMessage("at2", "risky")).thenReturn(msg("risky", "Recruiter <jobs@gamma.dev>", "gamma.careers@outlook.com",
				"Opening for you", "We came across your profile. Reply immediately if interested in this role."));
		worker.drain(5);

		mvc.perform(get("/api/inbox?filter=needs_reply").header("Authorization", token))
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[?(@.subject == 'Interview for SDE 1')].category").value("INTERVIEW"));
		String scams = mvc.perform(get("/api/inbox?filter=scams").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		assertThat((List<String>) JsonPath.read(scams, "$[*].category")).contains("SCAM");
		assertThat((List<String>) JsonPath.read(scams, "$[?(@.category == 'SCAM')].scamRisk")).containsExactly("HIGH");
		String all = mvc.perform(get("/api/inbox?filter=all").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		assertThat((List<String>) JsonPath.read(all, "$[*].subject")).hasSize(4).doesNotContain("Dinner");
		assertThat(jdbc.sql("SELECT count(*) FROM inbox_emails WHERE body LIKE '%home early%'").query(Integer.class).single()).isZero();

		// Second sync: nothing re-fetched.
		mvc.perform(post("/api/inbox/sync").header("Authorization", token)).andExpect(status().isAccepted());
		worker.drain(5);
		verify(gmail, times(1)).getMessage("at2", "interview");

		long interviewId = id(all, "Interview for SDE 1");
		long scamId = id(all, "Offer letter");
		long riskyId = id(all, "Opening for you");

		// --- drafts
		mvc.perform(post("/api/inbox/" + interviewId + "/draft").header("Authorization", token))
			.andExpect(jsonPath("$.to").value("talent@acme.com"))
			.andExpect(jsonPath("$.subject").value("Re: Interview for SDE 1"))
			.andExpect(jsonPath("$.body").value(org.hamcrest.Matchers.containsString("Ravi Kumar")))
			.andExpect(jsonPath("$.draftedBy").value("template"));
		mvc.perform(post("/api/inbox/" + scamId + "/draft").header("Authorization", token))
			.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("scam_blocked"));
		// Mismatched Reply-To: reply goes to the From address, not the outlook.com one.
		mvc.perform(post("/api/inbox/" + riskyId + "/draft").header("Authorization", token))
			.andExpect(status().isOk()).andExpect(jsonPath("$.to").value("jobs@gamma.dev"));

		// --- send (approve-to-send only)
		mvc.perform(post("/api/inbox/" + scamId + "/send").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\":\"Re\",\"body\":\"ok\",\"acknowledgeRisk\":true}")).andExpect(jsonPath("$.code").value("scam_blocked"));
		mvc.perform(post("/api/inbox/" + riskyId + "/send").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\":\"Re\",\"body\":\"ok\"}")).andExpect(jsonPath("$.code").value("risk_ack_required"));
		verify(gmail, never()).send(any(), any(), any());

		mvc.perform(post("/api/inbox/" + interviewId + "/send").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"subject\":\"Re: Interview for SDE 1\\r\\nBcc: x@evil.com\",\"body\":\"Thank you! Tuesday works.\"}"))
			.andExpect(status().isNoContent());
		ArgumentCaptor<String> raw = ArgumentCaptor.forClass(String.class);
		verify(gmail).send(eq("at2"), raw.capture(), eq("thread-interview"));
		String sent = new String(Base64.getUrlDecoder().decode(raw.getValue()), StandardCharsets.UTF_8);
		assertThat(sent).contains("From: ravi@gmail.com\r\n", "To: talent@acme.com\r\n", "In-Reply-To: <interview@acme.com>\r\n")
			.doesNotContain("\r\nBcc:");
		mvc.perform(get("/api/inbox/" + interviewId).header("Authorization", token))
			.andExpect(jsonPath("$.email.status").value("REPLIED"))
			.andExpect(jsonPath("$.body").value(org.hamcrest.Matchers.containsString("schedule an interview")));

		mvc.perform(put("/api/inbox/" + riskyId + "/status").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\":\"DONE\"}")).andExpect(status().isNoContent());
		mvc.perform(get("/api/inbox?filter=needs_reply").header("Authorization", token)).andExpect(jsonPath("$.length()").value(0));

		// --- paste check works without touching Gmail
		mvc.perform(post("/api/inbox/check").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"from\":\"HR <hr.wipro.jobs@gmail.com>\",\"subject\":\"Selected\",\"body\":\"Pay registration fee of Rs 2000 today. Direct joining, no interview.\"}"))
			.andExpect(jsonPath("$.scam.risk").value("HIGH")).andExpect(jsonPath("$.category").value("SCAM"));

		// --- disconnect: revoke + hard delete
		mvc.perform(delete("/api/gmail").header("Authorization", token)).andExpect(status().isNoContent());
		verify(gmail).revoke("1//secret-refresh");
		assertThat(jdbc.sql("SELECT count(*) FROM gmail_accounts").query(Integer.class).single()).isZero();
		assertThat(jdbc.sql("SELECT count(*) FROM inbox_emails").query(Integer.class).single()).isZero();
		String me = mvc.perform(get("/api/me").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		assertThat(audit.actionsFor(java.util.UUID.fromString(JsonPath.read(me, "$.id"))))
			.contains("GMAIL_CONNECTED", "GMAIL_SYNC", "EMAIL_SENT", "GMAIL_DISCONNECTED");
	}

	@Test
	void revokedAccessCleansUp() throws Exception {
		when(domainAge.ageDays(anyString())).thenReturn(Optional.empty());
		String token = signIn();
		String url = JsonPath.read(mvc.perform(post("/api/gmail/connect").header("Authorization", token))
			.andReturn().getResponse().getContentAsString(), "$.url");
		String state = UriComponentsBuilder.fromUri(URI.create(url)).build().getQueryParams().getFirst("state");
		when(gmail.exchangeCode(eq("cr"), anyString(), anyString()))
			.thenReturn(new GmailApi.Tokens("atr", "rt-revoked", GmailApi.SCOPE_READ + " " + GmailApi.SCOPE_COMPOSE));
		when(gmail.profileEmail("atr")).thenReturn("x@gmail.com");
		when(gmail.refreshAccessToken("rt-revoked")).thenThrow(new GmailApi.RevokedException("gone"));
		mvc.perform(get("/api/gmail/oauth/callback").param("code", "cr").param("state", state));
		worker.drain(3);
		mvc.perform(get("/api/gmail/status").header("Authorization", token)).andExpect(jsonPath("$.connected").value(false));
	}

	private static GmailApi.MessageRef ref(String id) {
		return new GmailApi.MessageRef(id, "thread-" + id);
	}

	private static GmailApi.Message msg(String id, String from, String replyTo, String subject, String body) {
		Map<String, String> h = new LinkedHashMap<>();
		h.put("from", from);
		h.put("subject", subject);
		h.put("message-id", "<" + id + "@acme.com>");
		if (replyTo != null) {
			h.put("reply-to", replyTo);
		}
		return new GmailApi.Message(id, "thread-" + id, h, body, Instant.now());
	}

	private static long id(String listJson, String subject) {
		List<Integer> ids = JsonPath.read(listJson, "$[?(@.subject == '" + subject + "')].id");
		return ids.getFirst();
	}

	private String signIn() throws Exception {
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"gmail-" + System.nanoTime() + "@example.com\",\"name\":\"Ravi\",\"acceptPrivacy\":true}"))
			.andReturn().getResponse().getContentAsString();
		String token = "Bearer " + JsonPath.read(body, "$.token");
		mvc.perform(put("/api/profile").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"fullName\":\"Ravi Kumar\",\"experienceLevel\":\"FRESHER\",\"skills\":[\"Java\"]}"));
		return token;
	}

}
