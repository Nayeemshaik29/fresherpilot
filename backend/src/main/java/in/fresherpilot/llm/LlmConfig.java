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
		HttpClient http = HttpClient.newBuilder().connectTimeout(props.timeout()).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
		factory.setReadTimeout(props.timeout());
		List<LlmClient> providers = new ArrayList<>();
		if (props.gemini().configured()) {
			providers.add(new GeminiLlmClient(builder.clone().requestFactory(factory), props.gemini()));
		}
		if (props.groq().configured()) {
			providers.add(new GroqLlmClient(builder.clone().requestFactory(factory), props.groq()));
		}
		return new FallbackLlmClient(providers);
	}

}
