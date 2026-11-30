package in.fresherpilot.gmail;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** How old is a domain? Uses public RDAP (rdap.org) with a 30-day DB cache. Unknown → empty (never blocks). */
public interface DomainAgeLookup {

	Optional<Long> ageDays(String registrableDomain);

	class Rdap implements DomainAgeLookup {

		/** Big, well-known senders: no need to look up. */
		private static final Set<String> KNOWN = Set.of("google.com", "linkedin.com", "naukri.com", "greenhouse.io",
				"lever.co", "myworkday.com", "workday.com", "indeed.com", "hackerrank.com", "hackerearth.com",
				"mettl.com", "codesignal.com", "microsoft.com", "amazon.com", "infosys.com", "tcs.com", "wipro.com",
				"accenture.com", "capgemini.com", "cognizant.com", "hcltech.com", "internshala.com", "instahyre.com",
				"wellfound.com", "foundit.in", "github.com");

		private static final Logger log = LoggerFactory.getLogger(Rdap.class);

		private final RestClient http;

		private final JdbcClient jdbc;

		Rdap(RestClient http, JdbcClient jdbc) {
			this.http = http;
			this.jdbc = jdbc;
		}

		@Override
		public Optional<Long> ageDays(String domain) {
			if (domain == null || KNOWN.contains(domain) || Domains.isFreeMail(domain)) {
				return Optional.empty();
			}
			var cached = jdbc.sql("SELECT registered_at FROM domain_ages WHERE domain = ? AND checked_at > now() - interval '30 days'")
				.param(domain).query((rs, n) -> Optional.ofNullable(rs.getObject(1, LocalDate.class))).optional();
			LocalDate registered;
			if (cached.isPresent()) {
				registered = cached.get().orElse(null);
			}
			else {
				registered = fetch(domain);
				jdbc.sql("""
						INSERT INTO domain_ages (domain, registered_at) VALUES (?, ?)
						ON CONFLICT (domain) DO UPDATE SET registered_at = EXCLUDED.registered_at, checked_at = now()
						""").params(domain, registered).update();
			}
			return Optional.ofNullable(registered).map(d -> ChronoUnit.DAYS.between(d, LocalDate.now(ZoneOffset.UTC)));
		}

		private LocalDate fetch(String domain) {
			try {
				JsonNode res = http.get().uri("https://rdap.org/domain/{d}", domain).retrieve().body(JsonNode.class);
				for (JsonNode e : res == null ? java.util.List.<JsonNode>of() : res.path("events")) {
					if ("registration".equals(e.path("eventAction").asString())) {
						return OffsetDateTime.parse(e.path("eventDate").asString()).toLocalDate();
					}
				}
			}
			catch (HttpClientErrorException.NotFound e) {
				return null;
			}
			catch (RuntimeException e) {
				log.debug("RDAP lookup failed for {}: {}", domain, e.toString());
			}
			return null;
		}

	}

}
