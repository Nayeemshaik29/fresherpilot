package in.fresherpilot.llm;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;

/** Groq's OpenAI-compatible chat completions API in JSON mode. */
class GroqLlmClient implements LlmClient {

	private final RestClient http;

	private final String model;

	GroqLlmClient(RestClient.Builder builder, LlmProperties.Provider cfg) {
		this.model = cfg.model();
		this.http = builder.baseUrl(cfg.baseUrl()).defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + cfg.apiKey()).build();
	}

	@Override
	public String name() {
		return "groq";
	}

	@Override
	public LlmResult completeJson(LlmRequest req) {
		Map<String, Object> body = new HashMap<>();
		body.put("model", model);
		body.put("temperature", 0.1);
		body.put("response_format", Map.of("type", "json_object"));
		body.put("messages", List.of(Map.of("role", "system", "content", req.system()),
				Map.of("role", "user", "content", req.userData())));
		if (model.startsWith("openai/gpt-oss")) {
			// Reasoning models spend completion tokens on thinking; keep it short and leave room for the answer.
			body.put("reasoning_effort", "low");
			body.put("max_completion_tokens", req.maxOutputTokens() * 2);
		}
		else {
			body.put("max_completion_tokens", req.maxOutputTokens());
		}
		JsonNode res;
		try {
			res = http.post().uri("/chat/completions").contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
				.body(JsonNode.class);
		}
		catch (RestClientException e) {
			throw new LlmException("Groq call failed: " + e.getClass().getSimpleName(), e);
		}
		String text = res == null ? "" : res.path("choices").path(0).path("message").path("content").asString("");
		if (text.isBlank()) {
			throw new LlmException("Groq returned no content");
		}
		return new LlmResult(text, res.path("usage").path("total_tokens").asInt(0), name());
	}

}
