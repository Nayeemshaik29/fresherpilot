package in.fresherpilot.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeminiEmbeddingClientTest {

	@Test
	void batchesTextsRequests768DimsAndNormalises() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var client = new GeminiEmbeddingClient(builder, "https://g.test/v1beta", "k", "gemini-embedding-001");
		String values = String.join(",", Collections.nCopies(768, "2.0"));
		server.expect(requestTo("https://g.test/v1beta/models/gemini-embedding-001:batchEmbedContents"))
			.andExpect(header("x-goog-api-key", "k"))
			.andExpect(jsonPath("$.requests.length()").value(2))
			.andExpect(jsonPath("$.requests[0].outputDimensionality").value(768))
			.andExpect(jsonPath("$.requests[0].model").value("models/gemini-embedding-001"))
			.andRespond(withSuccess("{\"embeddings\":[{\"values\":[" + values + "]},{\"values\":[" + values + "]}]}",
					MediaType.APPLICATION_JSON));
		List<float[]> out = client.embed(List.of("java dev", "react dev"));
		assertThat(out).hasSize(2);
		double norm = 0;
		for (float x : out.getFirst()) {
			norm += x * x;
		}
		assertThat(norm).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-4));
		assertThat(EmbeddingClient.toPgVector(new float[] { 1f, 0.5f })).isEqualTo("[1.0,0.5]");
	}

}
