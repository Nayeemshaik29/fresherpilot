package in.fresherpilot.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import in.fresherpilot.llm.LlmClient.LlmRequest;
import in.fresherpilot.llm.LlmClient.LlmResult;

class LlmClientsTest {

	private static final LlmRequest REQ = new LlmRequest("sys", "<resume>data</resume>", 100);

	@Test
	void geminiSendsKeyInHeaderAndReadsTextAndUsage() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var client = new GeminiLlmClient(builder, new LlmProperties.Provider("k-123", "gemini-flash-lite-latest", "https://g.test/v1beta"));
		server.expect(requestTo("https://g.test/v1beta/models/gemini-flash-lite-latest:generateContent"))
			.andExpect(header("x-goog-api-key", "k-123"))
			.andExpect(jsonPath("$.systemInstruction.parts[0].text").value("sys"))
			.andExpect(jsonPath("$.contents[0].parts[0].text").value("<resume>data</resume>"))
			.andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
			.andRespond(withSuccess("""
					{"candidates":[{"content":{"parts":[{"text":"{\\"a\\":"},{"text":"1}"}]}}],
					 "usageMetadata":{"totalTokenCount":42}}""", MediaType.APPLICATION_JSON));
		LlmResult r = client.completeJson(REQ);
		assertThat(r.json()).isEqualTo("{\"a\":1}");
		assertThat(r.totalTokens()).isEqualTo(42);
		assertThat(r.provider()).isEqualTo("gemini");
		server.verify();
	}

	@Test
	void geminiQuotaErrorBecomesLlmException() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var client = new GeminiLlmClient(builder, new LlmProperties.Provider("k", "m", "https://g.test"));
		server.expect(requestTo("https://g.test/models/m:generateContent")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		assertThatThrownBy(() -> client.completeJson(REQ)).isInstanceOf(LlmException.class);
	}

	@Test
	void groqUsesBearerJsonModeAndReadsContent() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var client = new GroqLlmClient(builder, new LlmProperties.Provider("gk", "llama-x", "https://groq.test/v1"));
		server.expect(requestTo("https://groq.test/v1/chat/completions"))
			.andExpect(header("Authorization", "Bearer gk"))
			.andExpect(jsonPath("$.response_format.type").value("json_object"))
			.andExpect(jsonPath("$.messages[0].role").value("system"))
			.andExpect(jsonPath("$.messages[1].content").value("<resume>data</resume>"))
			.andRespond(withSuccess("""
					{"choices":[{"message":{"content":"{\\"ok\\":true}"}}],"usage":{"total_tokens":7}}""",
					MediaType.APPLICATION_JSON));
		LlmResult r = client.completeJson(REQ);
		assertThat(r.json()).isEqualTo("{\"ok\":true}");
		assertThat(r.totalTokens()).isEqualTo(7);
		server.verify();
	}

	@Test
	void fallbackTriesNextProviderAndFailsWhenAllFail() {
		LlmClient broken = stub("gemini", null);
		LlmClient working = stub("groq", new LlmResult("{}", 1, "groq"));
		assertThat(new FallbackLlmClient(List.of(broken, working)).completeJson(REQ).provider()).isEqualTo("groq");
		assertThatThrownBy(() -> new FallbackLlmClient(List.of(broken)).completeJson(REQ)).isInstanceOf(LlmException.class);
		assertThat(new FallbackLlmClient(List.of()).available()).isFalse();
	}

	private static LlmClient stub(String name, LlmResult result) {
		return new LlmClient() {
			@Override
			public String name() {
				return name;
			}

			@Override
			public LlmResult completeJson(LlmRequest request) {
				if (result == null) {
					throw new LlmException(name + " down");
				}
				return result;
			}
		};
	}

}
