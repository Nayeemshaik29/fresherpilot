package in.fresherpilot.llm;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Free tiers are small (Gemini Flash can be ~20 requests/day per project), so every caller caches, and each user
 * gets a daily request + token budget.
 */
@ConfigurationProperties("app.llm")
public record LlmProperties(Provider gemini, Provider groq, String embeddingModel, Duration timeout,
		int dailyRequestsPerUser, int dailyTokensPerUser, boolean personalDataAllowed) {

	public record Provider(String apiKey, String model, String baseUrl) {

		public boolean configured() {
			return apiKey != null && !apiKey.isBlank();
		}

	}

}
