package in.fresherpilot.jobs;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.jobs")
public record JobsProperties(String ingestCron, boolean ingestOnStartup, int retentionDays, int maxMatchesPerUser,
		Sources sources) {

	public record Sources(Greenhouse greenhouse, Lever lever, Toggle ashby, Toggle smartrecruiters, Toggle remotive, Adzuna adzuna, Jooble jooble) {
	}

	public record Greenhouse(boolean enabled, List<String> boards) {
	}

	public record Lever(boolean enabled, List<String> companies) {
	}

	public record Toggle(boolean enabled) {
	}

	public record Adzuna(String appId, String appKey, List<String> queries) {

		public boolean configured() {
			return appId != null && !appId.isBlank() && appKey != null && !appKey.isBlank();
		}

	}

	public record Jooble(String apiKey, List<String> queries) {

		public boolean configured() {
			return apiKey != null && !apiKey.isBlank();
		}

	}

}
