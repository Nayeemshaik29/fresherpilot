package in.fresherpilot.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {

	private static MockHttpServletRequest req(String header, String value) {
		MockHttpServletRequest r = new MockHttpServletRequest();
		r.setRemoteAddr("10.1.2.3");
		if (header != null) {
			r.addHeader(header, value);
		}
		return r;
	}

	@Test
	void usesTheSocketAddressWhenNoHeaderIsConfigured() {
		assertThat(RateLimitFilter.clientIp(req("CF-Connecting-IP", "203.0.113.9"), "")).isEqualTo("10.1.2.3");
	}

	@Test
	void usesTheConfiguredHeader() {
		assertThat(RateLimitFilter.clientIp(req("CF-Connecting-IP", "203.0.113.9"), "CF-Connecting-IP")).isEqualTo("203.0.113.9");
		assertThat(RateLimitFilter.clientIp(req("CF-Connecting-IP", "2001:db8::7"), "CF-Connecting-IP")).isEqualTo("2001:db8::7");
	}

	@Test
	void fallsBackWhenTheHeaderIsMissingOrNotAnAddress() {
		assertThat(RateLimitFilter.clientIp(req(null, null), "CF-Connecting-IP")).isEqualTo("10.1.2.3");
		assertThat(RateLimitFilter.clientIp(req("CF-Connecting-IP", "<script>x</script>"), "CF-Connecting-IP")).isEqualTo("10.1.2.3");
		assertThat(RateLimitFilter.clientIp(req("CF-Connecting-IP", "a".repeat(300)), "CF-Connecting-IP")).isEqualTo("10.1.2.3");
	}
}
