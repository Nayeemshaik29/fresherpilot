package in.fresherpilot.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import tools.jackson.databind.JsonNode;

/**
 * Gemini {@code batchEmbedContents} with 768-dim output. Truncated-dimension Gemini embeddings are not unit length, so
 * we normalise them for cosine distance.
 */
class GeminiEmbeddingClient implements EmbeddingClient {

	static final int MAX_BATCH = 50;

	private static final int MAX_CHARS = 6000;

	private final RestClient http;

	private final String model;

	GeminiEmbeddingClient(RestClient.Builder builder, String baseUrl, String apiKey, String model) {
		this.model = model;
		this.http = builder.baseUrl(baseUrl).defaultHeader("x-goog-api-key", apiKey).build();
	}

	@Override
	public boolean available() {
		return true;
	}

	@Override
	public List<float[]> embed(List<String> texts) {
		if (texts.isEmpty()) {
			return List.of();
		}
		if (texts.size() > MAX_BATCH) {
			throw new IllegalArgumentException("Max " + MAX_BATCH + " texts per call");
		}
		List<Map<String, Object>> requests = texts.stream()
			.map(t -> Map.<String, Object>of("model", "models/" + model,
					"content", Map.of("parts", List.of(Map.of("text", t.length() > MAX_CHARS ? t.substring(0, MAX_CHARS) : t))),
					"taskType", "SEMANTIC_SIMILARITY", "outputDimensionality", DIMENSIONS))
			.toList();
		JsonNode res;
		try {
			res = http.post().uri("/models/{model}:batchEmbedContents", model).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("requests", requests)).retrieve().body(JsonNode.class);
		}
		catch (RestClientException e) {
			throw new LlmException("Gemini embedding failed: " + e.getClass().getSimpleName(), e);
		}
		JsonNode embeddings = res == null ? null : res.path("embeddings");
		if (embeddings == null || embeddings.size() != texts.size()) {
			throw new LlmException("Gemini returned wrong number of embeddings");
		}
		List<float[]> out = new ArrayList<>(texts.size());
		for (JsonNode e : embeddings) {
			JsonNode values = e.path("values");
			if (values.size() != DIMENSIONS) {
				throw new LlmException("Unexpected embedding size " + values.size());
			}
			float[] v = new float[DIMENSIONS];
			for (int i = 0; i < DIMENSIONS; i++) {
				v[i] = (float) values.get(i).asDouble();
			}
			out.add(normalize(v));
		}
		return out;
	}

	static float[] normalize(float[] v) {
		double sum = 0;
		for (float x : v) {
			sum += x * x;
		}
		double norm = Math.sqrt(sum);
		if (norm == 0) {
			return v;
		}
		for (int i = 0; i < v.length; i++) {
			v[i] = (float) (v[i] / norm);
		}
		return v;
	}

}
