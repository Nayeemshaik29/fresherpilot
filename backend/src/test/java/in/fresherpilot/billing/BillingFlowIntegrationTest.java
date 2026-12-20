package in.fresherpilot.billing;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.TestcontainersConfiguration;

/** UPI payments switched on; owner@example.com approves. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.billing.upi-id=noscambro@ybl", "app.billing.payee-name=NoScamBro",
		"app.billing.admin-emails=Owner@Example.com" })
class BillingFlowIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcClient jdbc;

	private String checkout(String me) throws Exception {
		String res = mvc.perform(as(me, post("/api/billing/checkout"), "{}")).andExpect(status().isOk())
			.andExpect(jsonPath("$.upiId").value("noscambro@ybl")).andExpect(jsonPath("$.amount").value(7900)).andReturn().getResponse().getContentAsString();
		String link = JsonPath.read(res, "$.upiLink");
		assertThat(link).startsWith("upi://pay?pa=noscambro%40ybl&pn=NoScamBro&am=79.00&cu=INR&tn=NoScamBro%20Pro%20");
		return JsonPath.read(res, "$.orderId");
	}

	@Test
	void payClaimApproveAndUnlock() throws Exception {
		String me = signIn("pay-" + UUID.randomUUID() + "@example.com");
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.available").value(true)).andExpect(jsonPath("$.live").value(true))
			.andExpect(jsonPath("$.pro").value(false)).andExpect(jsonPath("$.priceRupees").value(79)).andExpect(jsonPath("$.admin").value(false));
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

		String order = checkout(me);
		// Opening the pay screen again reuses the same order.
		org.assertj.core.api.Assertions.assertThat(checkout(me)).isEqualTo(order);

		// A UTR must be 12 digits; someone else can't claim my order.
		mvc.perform(as(me, post("/api/billing/claim"), claim(order, "12345"))).andExpect(status().isBadRequest());
		String other = signIn("other-" + UUID.randomUUID() + "@example.com");
		mvc.perform(as(other, post("/api/billing/claim"), claim(order, "512345678901"))).andExpect(jsonPath("$.code").value("payment_not_verified"));

		mvc.perform(as(me, post("/api/billing/claim"), claim(order, "512345678901"))).andExpect(status().isOk())
			.andExpect(jsonPath("$.pro").value(false)).andExpect(jsonPath("$.pendingSince").isNotEmpty());
		// Claiming again, or the same UTR on another order, is refused.
		mvc.perform(as(me, post("/api/billing/claim"), claim(order, "512345678901"))).andExpect(jsonPath("$.code").value("payment_not_verified"));
		String otherOrder = checkout(other);
		mvc.perform(as(other, post("/api/billing/claim"), claim(otherOrder, "512345678901"))).andExpect(jsonPath("$.code").value("utr_used"));

		// Only the owner sees and approves claims; everyone else gets 404.
		mvc.perform(as(me, get("/api/billing/claims"), null)).andExpect(status().isNotFound());
		mvc.perform(as(me, post("/api/billing/claims/" + order + "/approve"), "{}")).andExpect(status().isNotFound());
		String owner = signIn("owner@example.com");
		mvc.perform(as(owner, get("/api/billing"), null)).andExpect(jsonPath("$.admin").value(true));
		mvc.perform(as(owner, get("/api/billing/claims"), null)).andExpect(jsonPath("$[?(@.orderId == '" + order + "')].utr").value("512345678901"));

		mvc.perform(as(owner, post("/api/billing/claims/" + order + "/approve"), "{}")).andExpect(status().isNoContent());
		String until = JsonPath.read(mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(true))
			.andExpect(jsonPath("$.payments[0].amountRupees").value(79)).andReturn().getResponse().getContentAsString(), "$.proUntil");
		// Approving twice doesn't add another 30 days.
		mvc.perform(as(owner, post("/api/billing/claims/" + order + "/approve"), "{}")).andExpect(status().isNoContent());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.proUntil").value(until));

		mvc.perform(as(me, post("/api/interviews"), "{}")).andExpect(status().isCreated());
		mvc.perform(as(me, post("/api/me/extension-token"), "{}")).andExpect(status().isOk());
		mvc.perform(as(me, get("/api/me/export"), null)).andExpect(jsonPath("$.payments[0].payment_id").value("512345678901"));
	}

	@Test
	void rejectedClaimFreesTheUtrAndShowsTheUser() throws Exception {
		String me = signIn("rej-" + UUID.randomUUID() + "@example.com");
		String order = checkout(me);
		mvc.perform(as(me, post("/api/billing/claim"), claim(order, "698765432109"))).andExpect(status().isOk());
		String owner = signIn("owner@example.com");
		mvc.perform(as(owner, post("/api/billing/claims/" + order + "/reject"), "{}")).andExpect(status().isNoContent());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(false)).andExpect(jsonPath("$.rejectedAt").isNotEmpty())
			.andExpect(jsonPath("$.pendingSince").isEmpty());
		// A typo'd UTR is free again: a fresh order can use it.
		String again = checkout(me);
		org.assertj.core.api.Assertions.assertThat(again).isNotEqualTo(order);
		mvc.perform(as(me, post("/api/billing/claim"), claim(again, "698765432109"))).andExpect(status().isOk());
	}

	@Test
	void claimWorksWithoutAUtr() throws Exception {
		String me = signIn("noutr-" + UUID.randomUUID() + "@example.com");
		String order = checkout(me);
		mvc.perform(as(me, post("/api/billing/claim"), "{\"orderId\":\"" + order + "\"}")).andExpect(status().isOk())
			.andExpect(jsonPath("$.pro").value(false)).andExpect(jsonPath("$.pendingSince").isNotEmpty());
		String owner = signIn("owner@example.com");
		mvc.perform(as(owner, post("/api/billing/claims/" + order + "/approve"), "{}")).andExpect(status().isNoContent());
		mvc.perform(as(me, get("/api/billing"), null)).andExpect(jsonPath("$.pro").value(true));
	}

	private static String claim(String order, String utr) {
		return "{\"orderId\":\"" + order + "\",\"utr\":\"" + utr + "\"}";
	}

	private String signIn(String email) throws Exception {
		return JsonPath.read(mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"Asha Rao\",\"acceptPrivacy\":true}").with(r -> {
				r.setRemoteAddr("10.9.0.1");
				return r;
			})).andReturn().getResponse().getContentAsString(), "$.token");
	}

	private void profile(String token) throws Exception {
		mvc.perform(as(token, put("/api/profile"), """
				{"fullName":"Asha Rao","experienceLevel":"FRESHER","skills":["Java"],"targetRoles":[],"preferredCities":[],"projects":[],"education":[],"experience":[]}"""))
			.andExpect(status().isOk());
	}

	private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req, String body) {
		req.header("Authorization", "Bearer " + token);
		return body == null ? req : req.contentType(MediaType.APPLICATION_JSON).content(body);
	}

}
