package in.fresherpilot.jobs.sources;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import in.fresherpilot.jobs.JobSource;
import in.fresherpilot.jobs.JobsProperties;
import in.fresherpilot.jobs.RawJob;
import tools.jackson.databind.JsonNode;

/**
 * Legal public job sources. Each reads an official API or a company's public job-board JSON, once a day.
 * The User-Agent is generic on purpose (no personal or project details sent to third parties).
 */
@Configuration(proxyBeanMethods = false)
public class JobSources {

	private static final Logger log = LoggerFactory.getLogger(JobSources.class);

	static RestClient.Builder http(RestClient.Builder builder) {
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
		factory.setReadTimeout(Duration.ofSeconds(30));
		return builder.clone().requestFactory(factory).defaultHeader(HttpHeaders.USER_AGENT, "FresherPilot-JobFetcher/1.0")
			.defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
	}

	@Bean
	JobSource greenhouseSource(JobsProperties props, RestClient.Builder builder) {
		return new GreenhouseSource(http(builder).baseUrl("https://boards-api.greenhouse.io/v1").build(), props.sources().greenhouse());
	}

	@Bean
	JobSource leverSource(JobsProperties props, RestClient.Builder builder) {
		return new LeverSource(http(builder).baseUrl("https://api.lever.co/v0").build(), props.sources().lever());
	}

	@Bean
	JobSource remotiveSource(JobsProperties props, RestClient.Builder builder) {
		return new RemotiveSource(http(builder).baseUrl("https://remotive.com/api").build(), props.sources().remotive().enabled());
	}

	@Bean
	JobSource adzunaSource(JobsProperties props, RestClient.Builder builder) {
		return new AdzunaSource(http(builder).baseUrl("https://api.adzuna.com/v1/api/jobs/in").build(), props.sources().adzuna());
	}

	@Bean
	JobSource joobleSource(JobsProperties props, RestClient.Builder builder) {
		return new JoobleSource(http(builder).baseUrl("https://jooble.org/api").build(), props.sources().jooble());
	}

	// ---------------------------------------------------------------- Greenhouse (public board API)

	static final class GreenhouseSource implements JobSource {

		private final RestClient http;

		private final JobsProperties.Greenhouse cfg;

		GreenhouseSource(RestClient http, JobsProperties.Greenhouse cfg) {
			this.http = http;
			this.cfg = cfg;
		}

		@Override
		public String id() {
			return "greenhouse";
		}

		@Override
		public boolean enabled() {
			return cfg.enabled() && cfg.boards() != null && !cfg.boards().isEmpty();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String board : cfg.boards()) {
				try {
					JsonNode res = http.get().uri("/boards/{board}/jobs?content=true", board.strip()).retrieve().body(JsonNode.class);
					for (JsonNode j : res == null ? List.<JsonNode>of() : res.path("jobs")) {
						String location = j.path("location").path("name").asString("");
						String company = j.path("company_name").asString(board).replaceAll("(?i)\\s+(job board|careers?)$", "").strip();
						out.add(new RawJob(board + ":" + j.path("id").asString(), j.path("title").asString(""), company,
								location, location.toLowerCase().contains("remote"), location,
								j.path("absolute_url").asString(""), j.path("content").asString(""), null,
								// updated_at: long-running openings keep an old first_published date.
								parseInstant(j.path("updated_at").asString(j.path("first_published").asString(null)))));
					}
				}
				catch (RuntimeException e) {
					log.warn("Greenhouse board {} failed: {}", board, e.toString());
				}
			}
			return out;
		}

	}

	// ---------------------------------------------------------------- Lever (public postings API)

	static final class LeverSource implements JobSource {

		private final RestClient http;

		private final JobsProperties.Lever cfg;

		LeverSource(RestClient http, JobsProperties.Lever cfg) {
			this.http = http;
			this.cfg = cfg;
		}

		@Override
		public String id() {
			return "lever";
		}

		@Override
		public boolean enabled() {
			return cfg.enabled() && cfg.companies() != null && !cfg.companies().isEmpty();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String company : cfg.companies()) {
				try {
					JsonNode res = http.get().uri("/postings/{company}?mode=json", company.strip()).retrieve().body(JsonNode.class);
					for (JsonNode j : res == null ? List.<JsonNode>of() : res) {
						String location = j.path("categories").path("location").asString("");
						boolean remote = "remote".equalsIgnoreCase(j.path("workplaceType").asString(""))
								|| location.toLowerCase().contains("remote");
						String region = j.path("country").asString("").equals("IN") ? "India " + location : location;
						long created = j.path("createdAt").asLong(0);
						String html = j.path("description").asString("") + j.path("additional").asString("");
						out.add(new RawJob(company + ":" + j.path("id").asString(), j.path("text").asString(""),
								capitalize(company), region, remote, region, j.path("hostedUrl").asString(""), html, null,
								created > 0 ? Instant.ofEpochMilli(created) : null));
					}
				}
				catch (RuntimeException e) {
					log.warn("Lever company {} failed: {}", company, e.toString());
				}
			}
			return out;
		}

	}

	// ---------------------------------------------------------------- Remotive (off by default: see application.yml)

	static final class RemotiveSource implements JobSource {

		private final RestClient http;

		private final boolean enabled;

		RemotiveSource(RestClient http, boolean enabled) {
			this.http = http;
			this.enabled = enabled;
		}

		@Override
		public String id() {
			return "remotive";
		}

		@Override
		public boolean enabled() {
			return enabled;
		}

		@Override
		public List<RawJob> fetch() {
			JsonNode res = http.get().uri("/remote-jobs?category=software-dev&limit=200").retrieve().body(JsonNode.class);
			List<RawJob> out = new ArrayList<>();
			for (JsonNode j : res == null ? List.<JsonNode>of() : res.path("jobs")) {
				String region = j.path("candidate_required_location").asString("");
				out.add(new RawJob(j.path("id").asString(), j.path("title").asString(""), j.path("company_name").asString("").strip(),
						"Remote (" + region + ")", true, region, j.path("url").asString(""), j.path("description").asString(""),
						blankToNull(j.path("salary").asString("")), parseInstant(j.path("publication_date").asString(null))));
			}
			return out;
		}

	}

	// ---------------------------------------------------------------- Adzuna (India API, needs free key)

	static final class AdzunaSource implements JobSource {

		private final RestClient http;

		private final JobsProperties.Adzuna cfg;

		AdzunaSource(RestClient http, JobsProperties.Adzuna cfg) {
			this.http = http;
			this.cfg = cfg;
		}

		@Override
		public String id() {
			return "adzuna";
		}

		@Override
		public boolean enabled() {
			return cfg.configured();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String query : cfg.queries()) {
				JsonNode res = http.get()
					.uri(u -> u.path("/search/1").queryParam("app_id", cfg.appId()).queryParam("app_key", cfg.appKey())
						.queryParam("what", query.strip()).queryParam("results_per_page", 50).queryParam("max_days_old", 14)
						.queryParam("content-type", "application/json").build())
					.retrieve().body(JsonNode.class);
				for (JsonNode j : res == null ? List.<JsonNode>of() : res.path("results")) {
					String salary = j.hasNonNull("salary_min") ? "₹" + j.path("salary_min").asLong() + "–₹" + j.path("salary_max").asLong() + " / year" : null;
					String location = j.path("location").path("display_name").asString("India");
					out.add(new RawJob(j.path("id").asString(), j.path("title").asString(""),
							j.path("company").path("display_name").asString("Unknown company"), location.contains("India") ? location : location + ", India",
							false, null, j.path("redirect_url").asString(""), j.path("description").asString(""), salary,
							parseInstant(j.path("created").asString(null))));
				}
			}
			return out;
		}

	}

	// ---------------------------------------------------------------- Jooble (API, needs free key)

	static final class JoobleSource implements JobSource {

		private final RestClient http;

		private final JobsProperties.Jooble cfg;

		JoobleSource(RestClient http, JobsProperties.Jooble cfg) {
			this.http = http;
			this.cfg = cfg;
		}

		@Override
		public String id() {
			return "jooble";
		}

		@Override
		public boolean enabled() {
			return cfg.configured();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String query : cfg.queries()) {
				JsonNode res = http.post().uri("/{key}", cfg.apiKey()).contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("keywords", query.strip(), "location", "India", "page", "1")).retrieve().body(JsonNode.class);
				for (JsonNode j : res == null ? List.<JsonNode>of() : res.path("jobs")) {
					String location = j.path("location").asString("India");
					String type = j.path("type").asString("");
					out.add(new RawJob(j.path("id").asString(), j.path("title").asString(""), j.path("company").asString("Unknown company"),
							location.toLowerCase().contains("india") ? location : location + ", India", type.toLowerCase().contains("remote"),
							"India", j.path("link").asString(""), j.path("snippet").asString(""), blankToNull(j.path("salary").asString("")),
							parseInstant(j.path("updated").asString(null))));
				}
			}
			return out;
		}

	}

	// ---------------------------------------------------------------- helpers

	static Instant parseInstant(String s) {
		if (s == null || s.isBlank()) {
			return null;
		}
		try {
			return OffsetDateTime.parse(s).toInstant();
		}
		catch (DateTimeParseException e) {
			try {
				return java.time.LocalDateTime.parse(s.length() > 19 ? s.substring(0, 19) : s).toInstant(java.time.ZoneOffset.UTC);
			}
			catch (DateTimeParseException e2) {
				return null;
			}
		}
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

}
