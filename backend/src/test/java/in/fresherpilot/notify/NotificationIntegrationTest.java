package in.fresherpilot.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.UUID;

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

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.queue.TaskWorker;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.auth.frontend-url=http://app.test" })
class NotificationIntegrationTest {

	/** A real (random) JWT secret so unsubscribe-link signatures are derived from it, as in production. */
	@org.springframework.test.context.DynamicPropertySource
	static void jwtSecret(org.springframework.test.context.DynamicPropertyRegistry registry) {
		byte[] key = new byte[32];
		new java.security.SecureRandom().nextBytes(key);
		registry.add("app.auth.jwt-secret", () -> Base64.getEncoder().encodeToString(key));
	}

	static final String FCM = "https://fcm.googleapis.com/fcm/send/abc123";

	static final String P256DH = Base64.getUrlEncoder().withoutPadding()
		.encodeToString(WebPushCrypto.encodePublic((java.security.interfaces.ECPublicKey) WebPushCrypto.newKeyPair().getPublic()));

	static final String AUTH = Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	DigestService digests;

	@Autowired
	NotificationService notifications;

	@Autowired
	TaskWorker worker;

	@MockitoBean
	PushGateway push;

	@MockitoBean
	EmailSender email;

	@Test
	void subscribeDigestPushEmailAndUnsubscribe() throws Exception {
		when(push.available()).thenReturn(true);
		when(push.publicKey()).thenReturn("BPUBLIC");
		when(email.available()).thenReturn(true);
		Session s = signIn();

		mvc.perform(get("/api/notifications/settings").header("Authorization", s.token()))
			.andExpect(jsonPath("$.pushAvailable").value(true)).andExpect(jsonPath("$.vapidPublicKey").value("BPUBLIC"))
			.andExpect(jsonPath("$.digestPush").value(true)).andExpect(jsonPath("$.digestEmail").value(false))
			.andExpect(jsonPath("$.digestHour").value(8)).andExpect(jsonPath("$.devices").value(0));

		// SSRF guard and key validation.
		subscribe(s, "https://169.254.169.254/latest", P256DH, AUTH).andExpect(jsonPath("$.code").value("bad_push_endpoint"));
		subscribe(s, FCM, "short", AUTH).andExpect(jsonPath("$.code").value("bad_push_keys"));
		subscribe(s, FCM, P256DH, AUTH).andExpect(status().isNoContent());

		mvc.perform(put("/api/notifications/settings").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"digestEmail\":true,\"digestHour\":7}"))
			.andExpect(jsonPath("$.digestEmail").value(true)).andExpect(jsonPath("$.digestHour").value(7)).andExpect(jsonPath("$.devices").value(1));
		mvc.perform(put("/api/notifications/settings").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"digestHour\":25}")).andExpect(status().isBadRequest());

		// Something to report: a job match, an email to reply to and a scam alert.
		long jobId = jdbc.sql("INSERT INTO jobs (source, external_id, title, company, apply_url, content_hash) VALUES ('t', ?, 'SDE 1', 'Acme', 'https://a.test', 'h') RETURNING id")
			.param(UUID.randomUUID().toString()).query(Long.class).single();
		jdbc.sql("INSERT INTO job_matches (user_id, job_id, score, reason) VALUES (?, ?, 0.9, 'r')").params(s.id(), jobId).update();
		jdbc.sql("INSERT INTO inbox_emails (user_id, gmail_id, subject, category, needs_reply) VALUES (?, 'g1', 'Interview', 'INTERVIEW', true)").param(s.id()).update();
		jdbc.sql("INSERT INTO inbox_emails (user_id, gmail_id, subject, category, scam_risk) VALUES (?, 'g2', 'Pay fee', 'SCAM', 'HIGH')").param(s.id()).update();

		// The hourly scheduler picks this user at 07:00 IST only, once a day.
		ZonedDateTime sevenAm = ZonedDateTime.now(ZoneId.of("Asia/Kolkata")).withHour(7);
		assertThat(digests.enqueueDue(sevenAm.withHour(9))).isZero();
		when(push.send(any(), anyString())).thenReturn(PushGateway.Result.SENT);
		assertThat(digests.enqueueDue(sevenAm)).isGreaterThanOrEqualTo(1);
		worker.drain(5);

		ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
		verify(push).send(eq(new PushGateway.Subscription(FCM, P256DH, AUTH)), payload.capture());
		assertThat(payload.getValue()).contains("1 possible job scam").contains("1 new job").contains("1 email to reply").contains("\"url\":\"/inbox\"");
		ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> unsub = ArgumentCaptor.forClass(String.class);
		verify(email).send(anyString(), eq("⚠ Job scam alert + your plan for today"), html.capture(), anyString(), unsub.capture());
		assertThat(html.getValue()).contains("SDE 1 at Acme").contains("Unsubscribe");
		assertThat(digests.enqueueDue(sevenAm)).isZero(); // already sent today

		// Signed unsubscribe link: forged signature does nothing, real one turns email off.
		String link = unsub.getValue().replace("http://app.test", "");
		mvc.perform(get(link.replaceAll("sig=[0-9a-f]+", "sig=00"))).andExpect(header().string("Location", "http://app.test/profile?unsubscribed=0"));
		mvc.perform(get(link)).andExpect(header().string("Location", "http://app.test/profile?unsubscribed=1"));
		mvc.perform(get("/api/notifications/settings").header("Authorization", s.token())).andExpect(jsonPath("$.digestEmail").value(false));

		// Push service says the subscription is gone → it's removed.
		when(push.send(any(), anyString())).thenReturn(PushGateway.Result.GONE);
		mvc.perform(post("/api/notifications/test").header("Authorization", s.token())).andExpect(jsonPath("$.sent").value(0));
		mvc.perform(get("/api/notifications/settings").header("Authorization", s.token())).andExpect(jsonPath("$.devices").value(0));

		subscribe(s, FCM, P256DH, AUTH).andExpect(status().isNoContent());
		mvc.perform(delete("/api/notifications/subscriptions").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"endpoint\":\"" + FCM + "\"}")).andExpect(status().isNoContent());
		mvc.perform(get("/api/notifications/settings").header("Authorization", s.token())).andExpect(jsonPath("$.devices").value(0));
	}

	@Test
	void emailOptInNeedsAConfiguredProviderAndEmptyDigestsAreNotSent() throws Exception {
		when(email.available()).thenReturn(false);
		Session s = signIn();
		mvc.perform(put("/api/notifications/settings").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"digestEmail\":true}")).andExpect(jsonPath("$.code").value("email_unavailable"));
		assertThat(digests.send(s.id())).isEmpty(); // nothing new for this user
		verify(email, never()).send(anyString(), anyString(), anyString(), anyString(), anyString());
	}

	private org.springframework.test.web.servlet.ResultActions subscribe(Session s, String endpoint, String p256dh, String auth) throws Exception {
		return mvc.perform(post("/api/notifications/subscriptions").header("Authorization", s.token()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"endpoint\":\"" + endpoint + "\",\"keys\":{\"p256dh\":\"" + p256dh + "\",\"auth\":\"" + auth + "\"}}"));
	}

	record Session(String token, UUID id) {
	}

	private Session signIn() throws Exception {
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"nt-" + System.nanoTime() + "@example.com\",\"name\":\"Ravi\",\"acceptPrivacy\":true}")).andReturn().getResponse().getContentAsString();
		String token = "Bearer " + JsonPath.read(body, "$.token");
		String me = mvc.perform(get("/api/me").header("Authorization", token)).andReturn().getResponse().getContentAsString();
		return new Session(token, UUID.fromString(JsonPath.read(me, "$.id")));
	}

}
