package in.fresherpilot.llm;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LlmProperties.class)
class LlmConfig {

	@Bean
	FallbackLlmClient llmClient(LlmProperties props, RestClient.Builder builder) {
		List<LlmClient> providers = new ArrayList<>();
		if (props.gemini().configured()) {
			providers.add(new GeminiLlmClient(builder.clone().requestFactory(factory(props)), props.gemini()));
		}
		if (props.groq().configured()) {
			providers.add(new GroqLlmClient(builder.clone().requestFactory(factory(props)), props.groq()));
		}
		return new FallbackLlmClient(providers);
	}

	@Bean
	EmbeddingClient embeddingClient(LlmProperties props, RestClient.Builder builder) {
		if (!props.gemini().configured()) {
			return new EmbeddingClient() {
				@Override
				public boolean available() {
					return false;
				}

				@Override
				public List<float[]> embed(List<String> texts) {
					throw new LlmException("Embeddings need GEMINI_API_KEY");
				}
			};
		}
		return new GeminiEmbeddingClient(builder.clone().requestFactory(factory(props)), props.gemini().baseUrl(),
				props.gemini().apiKey(), props.embeddingModel());
	}

	private static JdkClientHttpRequestFactory factory(LlmProperties props) {
		HttpClient http = HttpClient.newBuilder().connectTimeout(props.timeout()).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(props.timeout());
		return factory;
	}

}
