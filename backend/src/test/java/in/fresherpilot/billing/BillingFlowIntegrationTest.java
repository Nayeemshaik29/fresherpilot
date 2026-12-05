package in.fresherpilot.billing;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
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

/** Payments switched on with fake keys; Razorpay itself is mocked. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.billing.key-id=rzp_test_abc", "app.billing.key-secret=" + BillingFlowIntegrationTest.SECRET,
		"app.billing.webhook-secret=" + BillingFlowIntegrationTest.HOOK })
class BillingFlowIntegrationTest {

	static final String SECRET = "key-secret-for-tests";

	static final String HOOK = "webhook-secret-for-tests";

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	@MockitoBean
	RazorpayClient razorpay;

	static String sign(String data, String secret) throws Exception {
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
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

		when(razorpay.createOrder(anyInt(), anyString(), any())).thenReturn(new RazorpayClient.Order("order_Abc123456", 7900, "INR"));
		mvc.perform(as(me, post("/api/billing/checkout"), "{}")).andExpect(jsonPath("$.orderId").value("order_Abc123456"))
			.andExpect(jsonPath("$.amount").value(7900)).andExpect(jsonPath("$.keyId").value("rzp_test_abc"));

		// A forged signature, or someone else confirming my order, unlocks nothing.
		mvc.perform(as(me, post("/api/billing/confirm"), confirm("order_Abc123456", "pay_Xyz123456", sign("order_Abc123456|pay_Xyz123456", "wrong"))))
			.andExpect(jsonPath("$.code").value("payment_not_verified"));
		String other = signIn();
		mvc.perform(as(other, post("/api/billing/confirm"), confirm("order_Abc123456", "pay_Xyz123456", sign("order_Abc123456|pay_Xyz123456", SECRET))))
			.andExpect(jsonPath("$.code").value("payment_not_verified"));

		// Paid less than the order: no Pro.
		when(razorpay.payment("pay_Low1234567")).thenReturn(new RazorpayClient.Payment("pay_Low1234567", "order_Abc123456", 100, "INR", "captured"));
		mvc.perform(as(me, post("/api/billing/confirm"), confirm("order_Abc123456", "pay_Low1234567", sign("order_Abc123456|pay_Low1234567", SECRET))))
			.andExpect(jsonPath("$.pro").value(false));
		jdbc.sql("UPDATE payments SET status = 'CREATED', payment_id = NULL").update();

		when(razorpay.payment("pay_Xyz123456")).thenReturn(new RazorpayClient.Payment("pay_Xyz123456", "order_Abc123456", 7900, "INR", "captured"));
		mvc.perform(as(me, post("/api/billing/confirm"), confirm("order_Abc123456", "pay_Xyz123456", sign("order_Abc123456|pay_Xyz123456", SECRET))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.pro").value(true)).andExpect(jsonPath("$.payments[0].amountRupees").value(79));
		// Confirming twice doesn't add another 30 days.
		String until = JsonPath.read(mvc.perform(as(me, get("/api/billing"), null)).andReturn().getResponse().getContentAsString(), "$.proUntil");
		mvc.perform(as(me, post("/api/billing/confirm"), confirm("order_Abc123456", "pay_Xyz123456", sign("order_Abc123456|pay_Xyz123456", SECRET))))
			.andExpect(jsonPath("$.proUntil").value(until));

		mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isCreated());
		mvc.perform(as(me, post("/api/me/extension-token"), "{}")).andExpect(status().isOk());
		mvc.perform(as(me, get("/api/me/export"), null)).andExpect(jsonPath("$.payments[0].payment_id").value("pay_Xyz123456"));
	}

	@Test
	void webhookOnlyTrustsRazorpaysSignature() throws Exception {
		String me = signIn();
		when(razorpay.createOrder(anyInt(), anyString(), any())).thenReturn(new RazorpayClient.Order("order_Hook12345", 7900, "INR"));
		mvc.perform(as(me, post("/api/billing/checkout"), "{}")).andExpect(status().isOk());
		String body = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_Hook12345\",\"order_id\":\"order_Hook12345\",\"amount\":7900,\"currency\":\"INR\",\"status\":\"captured\"}}}}";

		mvc.perform(post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
		mvc.perform(post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).header("X-Razorpay-Signature", sign(body, "guess")).content(body))
			.andExpect(status().isBadRequest());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(false));

		mvc.perform(post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).header("X-Razorpay-Signature", sign(body, HOOK)).content(body))
			.andExpect(status().isNoContent());
		mvc.perform(post("/api/billing/webhook").contentType(MediaType.APPLICATION_JSON).header("X-Razorpay-Signature", sign(body, HOOK)).content(body))
			.andExpect(status().isNoContent());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(true)).andExpect(jsonPath("$.payments.length()").value(1));
	}

	private void profile(String token) throws Exception {
		mvc.perform(as(token, put("/api/profile"), """
				{"fullName":"Asha Rao","experienceLevel":"FRESHER","skills":["Java"],"targetRoles":[],"preferredCities":[],"projects":[],"education":[],"experience":[]}"""))
			.andExpect(status().isOk());
	}

	private static String confirm(String order, String pay, String sig) {
		return "{\"orderId\":\"" + order + "\",\"paymentId\":\"" + pay + "\",\"signature\":\"" + sig + "\"}";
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
