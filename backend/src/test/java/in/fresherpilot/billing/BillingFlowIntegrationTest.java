package in.fresherpilot.billing;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;

/** Payments switched on with fake sandbox keys; Cashfree itself is mocked. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.billing.app-id=TEST123abc", "app.billing.secret-key=" + BillingFlowIntegrationTest.SECRET })
class BillingFlowIntegrationTest {

	static final String SECRET = "cfsk_ma_test_secret_for_tests";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@MockitoBean
	CashfreeClient cashfree;

	static String sign(String ts, String body, String secret) throws Exception {
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return Base64.getEncoder().encodeToString(mac.doFinal((ts + body).getBytes(StandardCharsets.UTF_8)));
	}

	private String startCheckout(String me) throws Exception {
		when(cashfree.createOrder(anyString(), anyInt(), any(), anyString(), anyString(), any()))
			.thenAnswer(a -> new CashfreeClient.Session(a.getArgument(0), "session_abc"));
		String res = mvc.perform(as(me, post("/api/billing/checkout"), "{\"phone\":\"9876543210\"}")).andExpect(status().isOk())
			.andExpect(jsonPath("$.mode").value("sandbox")).andExpect(jsonPath("$.paymentSessionId").value("session_abc"))
			.andExpect(jsonPath("$.amount").value(7900)).andReturn().getResponse().getContentAsString();
		return JsonPath.read(res, "$.orderId");
	}

	@Test
	void payConfirmAndUnlock() throws Exception {
		String me = signIn();
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.available").value(true)).andExpect(jsonPath("$.live").value(false))
			.andExpect(jsonPath("$.pro").value(false)).andExpect(jsonPath("$.priceRupees").value(79));
		// Free: the extension is Pro, and only 3 interviews a month.
		mvc.perform(as(me, post("/api/me/extension-token"), "{}")).andExpect(status().isPaymentRequired()).andExpect(jsonPath("$.code").value("pro_required"));
		profile(me);
		// Started but never answered: doesn't use up the free ones.
		for (int i = 0; i < 4; i++) {
			mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isCreated());
		}
		for (int i = 0; i < 3; i++) {
			String id = JsonPath.read(mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id").toString();
			mvc.perform(as(me, put("/api/interviews/" + id + "/answers/0"), "{\"answer\":\"I studied at JNTU\"}")).andExpect(status().isOk());
		}
		mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isPaymentRequired());

		// Cashfree needs a real-looking mobile number.
		mvc.perform(as(me, post("/api/billing/checkout"), "{\"phone\":\"12345\"}")).andExpect(status().isBadRequest());
		String order = startCheckout(me);

		// Not paid yet: nothing changes. Someone else confirming my order is refused.
		when(cashfree.successfulPayment(order)).thenReturn(Optional.empty());
		mvc.perform(as(me, post("/api/billing/confirm"), confirm(order))).andExpect(jsonPath("$.pro").value(false));
		String other = signIn();
		mvc.perform(as(other, post("/api/billing/confirm"), confirm(order))).andExpect(jsonPath("$.code").value("payment_not_verified"));

		// Paid less than the order: no Pro.
		when(cashfree.successfulPayment(order)).thenReturn(Optional.of(new CashfreeClient.Paid("5114910001", 100, "INR")));
		mvc.perform(as(me, post("/api/billing/confirm"), confirm(order))).andExpect(jsonPath("$.pro").value(false));
		jdbc.sql("UPDATE payments SET status = 'CREATED', payment_id = NULL").update();

		when(cashfree.successfulPayment(order)).thenReturn(Optional.of(new CashfreeClient.Paid("5114910002", 7900, "INR")));
		mvc.perform(as(me, post("/api/billing/confirm"), confirm(order))).andExpect(status().isOk()).andExpect(jsonPath("$.pro").value(true))
			.andExpect(jsonPath("$.payments[0].amountRupees").value(79));
		// Confirming twice doesn't add another 30 days.
		String until = JsonPath.read(mvc.perform(as(me, get("/api/billing"), null)).andReturn().getResponse().getContentAsString(), "$.proUntil");
		mvc.perform(as(me, post("/api/billing/confirm"), confirm(order))).andExpect(jsonPath("$.proUntil").value(until));

		mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isCreated());
		mvc.perform(as(me, post("/api/me/extension-token"), "{}")).andExpect(status().isOk());
		mvc.perform(as(me, get("/api/me/export"), null)).andExpect(jsonPath("$.payments[0].payment_id").value("5114910002"));
	}

	@Test
	void webhookOnlyTrustsCashfreesSignatureAndCashfreesApi() throws Exception {
		String me = signIn();
		String order = startCheckout(me);
		String body = "{\"type\":\"PAYMENT_SUCCESS_WEBHOOK\",\"data\":{\"order\":{\"order_id\":\"" + order
				+ "\",\"order_amount\":79},\"payment\":{\"cf_payment_id\":\"5114910003\",\"payment_status\":\"SUCCESS\",\"payment_amount\":79}}}";
		String ts = "1733400000000";
		when(cashfree.successfulPayment(eq(order))).thenReturn(Optional.of(new CashfreeClient.Paid("5114910003", 7900, "INR")));

		mvc.perform(post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
		mvc.perform(hook(body, ts, sign(ts, body, "guess"))).andExpect(status().isBadRequest());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(false));

		mvc.perform(hook(body, ts, sign(ts, body, SECRET))).andExpect(status().isNoContent());
		mvc.perform(hook(body, ts, sign(ts, body, SECRET))).andExpect(status().isNoContent());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(true)).andExpect(jsonPath("$.payments.length()").value(1));
	}

	@Test
	void signatureHelperMatchesCashfreesScheme() throws Exception {
		org.assertj.core.api.Assertions.assertThat(CashfreeClient.validWebhook("1", "{}", sign("1", "{}", "k"), "k")).isTrue();
		org.assertj.core.api.Assertions.assertThat(CashfreeClient.validWebhook("2", "{}", sign("1", "{}", "k"), "k")).isFalse();
		org.assertj.core.api.Assertions.assertThat(CashfreeClient.paise(tools.jackson.databind.json.JsonMapper.builder().build().readTree("79.00"))).isEqualTo(7900);
	}

	private static MockHttpServletRequestBuilder hook(String body, String ts, String sig) {
		return post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).header("x-webhook-timestamp", ts).header("x-webhook-signature", sig).content(body);
	}

	private static String confirm(String order) {
		return "{\"orderId\":\"" + order + "\"}";
	}

	private void profile(String token) throws Exception {
		mvc.perform(as(token, put("/api/profile"), """
				{"fullName":"Asha Rao","experienceLevel":"FRESHER","skills":["Java"],"targetRoles":[],"preferredCities":[],"projects":[],"education":[],"experience":[]}"""))
			.andExpect(status().isOk());
	}

	private String signIn() throws Exception {
		return JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"pay-" + UUID.randomUUID() + "@example.com\",\"name\":\"Asha Rao\",\"acceptPrivacy\":true}").with(r -> {
				r.setRemoteAddr("10.9.0.1");
				return r;
			})).andReturn().getResponse().getContentAsString(), "$.token");
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req, String body) {
		req.header("Authorization", "Bearer " + token);
		return body == null ? req : req.contentType(MediaType.APPLICATION_JSON).content(body);
	}

}
