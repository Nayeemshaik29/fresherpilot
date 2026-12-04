package in.fresherpilot.jobs.sources;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import in.fresherpilot.companies.CompanyCatalog;
import in.fresherpilot.jobs.JobClassifier;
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
		return builder.clone().requestFactory(factory).defaultHeader(HttpHeaders.USER_AGENT, "NoScamBro-JobFetcher/1.0")
			.defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
	}

	@Bean
	JobSource greenhouseSource(JobsProperties props, CompanyCatalog catalog, RestClient.Builder builder) {
		return new GreenhouseSource(http(builder).baseUrl("https://boards-api.greenhouse.io/v1").build(), new JobsProperties.Greenhouse(props.sources().greenhouse().enabled(), catalog.boards("greenhouse")));
	}

	@Bean
	JobSource leverSource(JobsProperties props, CompanyCatalog catalog, RestClient.Builder builder) {
		return new LeverSource(http(builder).baseUrl("https://api.lever.co/v0").build(), new JobsProperties.Lever(props.sources().lever().enabled(), catalog.boards("lever")));
	}

	@Bean
	JobSource ashbySource(JobsProperties props, CompanyCatalog catalog, RestClient.Builder builder) {
		return new AshbySource(http(builder).baseUrl("https://api.ashbyhq.com/posting-api").build(), props.sources().ashby().enabled(), catalog.boards("ashby"));
	}

	@Bean
	JobSource smartRecruitersSource(JobsProperties props, CompanyCatalog catalog, RestClient.Builder builder) {
		return new SmartRecruitersSource(http(builder).baseUrl("https://api.smartrecruiters.com/v1").build(), props.sources().smartrecruiters().enabled(),
				catalog.boards("smartrecruiters"), Duration.ofMillis(150));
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
						keep(out, new RawJob(board + ":" + j.path("id").asString(), j.path("title").asString(""), company,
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
						keep(out, new RawJob(company + ":" + j.path("id").asString(), j.path("text").asString(""),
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

	// ---------------------------------------------------------------- Ashby (public job posting API)

	static final class AshbySource implements JobSource {

		private final RestClient http;

		private final boolean enabled;

		private final List<String> boards;

		AshbySource(RestClient http, boolean enabled, List<String> boards) {
			this.http = http;
			this.enabled = enabled;
			this.boards = boards;
		}

		@Override
		public String id() {
			return "ashby";
		}

		@Override
		public boolean enabled() {
			return enabled && !boards.isEmpty();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String board : boards) {
				try {
					JsonNode res = http.get().uri("/job-board/{board}", board).retrieve().body(JsonNode.class);
					for (JsonNode j : res == null ? List.<JsonNode>of() : res.path("jobs")) {
						if (!j.path("isListed").asBoolean(true)) {
							continue;
						}
						List<String> places = new ArrayList<>(List.of(place(j)));
						j.path("secondaryLocations").forEach(s -> places.add(place(s)));
						String location = String.join(" / ", places);
						keep(out, new RawJob(board + ":" + j.path("id").asString(), j.path("title").asString(""), board, location,
								j.path("isRemote").asBoolean(false), location, j.path("jobUrl").asString(""), j.path("descriptionHtml").asString(""),
								null, parseInstant(j.path("publishedAt").asString(null))));
					}
				}
				catch (RuntimeException e) {
					log.warn("Ashby board {} failed: {}", board, e.toString());
				}
			}
			return out;
		}

		private static String place(JsonNode n) {
			String name = n.path("location").asString("");
			String country = n.path("address").path("postalAddress").path("addressCountry").asString("");
			return country.isBlank() || name.contains(country) ? name : name + ", " + country;
		}

	}

	// ---------------------------------------------------------------- SmartRecruiters (public posting API)

	/** The list has no descriptions, so details are fetched one by one, only for junior-to-mid tech roles in India. */
	static final class SmartRecruitersSource implements JobSource {

		private static final int PAGE = 100;

		private static final int MAX_PAGES = 5;

		private static final int MAX_DETAILS = 60;

		private static final Pattern TECH = Pattern.compile(
				"(?i)\\b(engineer\\w*|developer|software|sde\\S*|programmer|data|analyst|qa|sdet|test\\w*|devops|cloud|security|cyber\\w*|java|python|react|\\.net|intern|internship|trainee|graduate|apprentice|fresher|it|support|ml|ai)\\b");

		private final RestClient http;

		private final boolean enabled;

		private final List<String> companies;

		private final Duration pause;

		SmartRecruitersSource(RestClient http, boolean enabled, List<String> companies, Duration pause) {
			this.http = http;
			this.enabled = enabled;
			this.companies = companies;
			this.pause = pause;
		}

		@Override
		public String id() {
			return "smartrecruiters";
		}

		@Override
		public boolean enabled() {
			return enabled && !companies.isEmpty();
		}

		@Override
		public List<RawJob> fetch() {
			List<RawJob> out = new ArrayList<>();
			for (String company : companies) {
				try {
					fetch(company, out);
				}
				catch (RuntimeException e) {
					log.warn("SmartRecruiters company {} failed: {}", company, e.toString());
				}
			}
			return out;
		}

		private void fetch(String company, List<RawJob> out) {
			int details = 0;
			for (int page = 0; page < MAX_PAGES; page++) {
				JsonNode res = http.get().uri("/companies/{c}/postings?country=in&limit={l}&offset={o}", company, PAGE, page * PAGE)
					.retrieve().body(JsonNode.class);
				JsonNode content = res == null ? null : res.path("content");
				for (JsonNode j : content == null ? List.<JsonNode>of() : content) {
					String title = j.path("name").asString("");
					if (!TECH.matcher(title).find() || JobClassifier.seniorTitle(title)) {
						continue;
					}
					if (details++ >= MAX_DETAILS) {
						return;
					}
					sleep();
					try {
						keep(out, detail(company, j));
					}
					catch (RuntimeException e) {
						log.warn("SmartRecruiters posting {} of {} failed: {}", j.path("id").asString(), company, e.toString());
					}
				}
				if (content == null || content.size() < PAGE) {
					return;
				}
			}
		}

		private RawJob detail(String company, JsonNode j) {
			String id = j.path("id").asString();
			JsonNode d = http.get().uri("/companies/{c}/postings/{id}", company, id).retrieve().body(JsonNode.class);
			StringBuilder html = new StringBuilder();
			d.path("jobAd").path("sections").forEach(s -> html.append("<p>").append(s.path("text").asString("")).append("</p>"));
			JsonNode loc = j.path("location");
			return new RawJob(company + ":" + id, j.path("name").asString(""), company, loc.path("fullLocation").asString(loc.path("city").asString("") + ", India").replaceAll("(,\\s*){2,}", ", "),
					loc.path("remote").asBoolean(false), "India", d.path("postingUrl").asString("https://jobs.smartrecruiters.com/" + company + "/" + id),
					html.toString(), null, parseInstant(j.path("releasedDate").asString(null)));
		}

		private void sleep() {
			try {
				Thread.sleep(pause);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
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

	/** Global boards list thousands of jobs; dropping the rest here keeps their descriptions out of memory. */
	private static void keep(List<RawJob> out, RawJob job) {
		if (JobClassifier.indiaEligible(job)) {
			out.add(job);
		}
	}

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
