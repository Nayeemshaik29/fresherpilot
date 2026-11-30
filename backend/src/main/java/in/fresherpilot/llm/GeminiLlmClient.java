package in.fresherpilot.llm;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;

/** Google Gemini `generateContent` REST API with JSON output mode. Key goes in a header, never the URL. */
class GeminiLlmClient implements LlmClient {

	private final RestClient http;

	private final String model;

	GeminiLlmClient(RestClient.Builder builder, LlmProperties.Provider cfg) {
		this.model = cfg.model();
		this.http = builder.baseUrl(cfg.baseUrl()).defaultHeader("x-goog-api-key", cfg.apiKey()).build();
	}

	@Override
	public String name() {
		return "gemini";
	}

	@Override
	public LlmResult completeJson(LlmRequest req) {
		Map<String, Object> body = Map.of(
				"systemInstruction", Map.of("parts", List.of(Map.of("text", req.system()))),
				"contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", req.userData())))),
				"generationConfig", Map.of("temperature", 0.1, "maxOutputTokens", req.maxOutputTokens(),
						"responseMimeType", "application/json"));
		JsonNode res;
		try {
			res = http.post()
				.uri("/models/{model}:generateContent", model)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(JsonNode.class);
		}
		catch (RestClientException e) {
			throw new LlmException("Gemini call failed: " + e.getClass().getSimpleName(), e);
		}
		if (res == null) {
			throw new LlmException("Gemini returned no body");
		}
		StringBuilder text = new StringBuilder();
		for (JsonNode part : res.path("candidates").path(0).path("content").path("parts")) {
			text.append(part.path("text").asString(""));
		}
		if (text.isEmpty()) {
			throw new LlmException("Gemini returned no text (finishReason="
					+ res.path("candidates").path(0).path("finishReason").asString("?") + ")");
		}
		return new LlmResult(text.toString(), res.path("usageMetadata").path("totalTokenCount").asInt(0), name());
	}

}
