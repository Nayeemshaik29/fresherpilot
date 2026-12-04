package in.fresherpilot.companies;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import in.fresherpilot.common.NotFoundException;
import in.fresherpilot.companies.CompanyCatalog.Company;
import in.fresherpilot.companies.CompanyCatalog.Contact;
import in.fresherpilot.companies.CompanyCatalog.Purpose;
import in.fresherpilot.jobs.JobClassifier;
import in.fresherpilot.profile.ProfileService;

@Service
public class CompanyService {

	/** First seen in the last day. A board's very first import is not "new", or everything would be on day one. */
	private static final String IS_NEW = "j.first_seen_at > now() - interval '24 hours' AND j.first_seen_at > b.started + interval '1 hour'";

	/** A job is open if it was still on the board at the last check. */
	private static final String BOARD_START = "SELECT source, board, min(first_seen_at) AS started, max(last_seen_at) AS latest FROM jobs WHERE board IS NOT NULL GROUP BY source, board";

	/** live=false: no public feed, so counts are unknown (not zero). */
	record Summary(String id, String name, String careersUrl, boolean live, int openings, int newToday, int fresher, boolean hasContacts) {
	}

	record Overview(int companies, int openings, int newToday, Instant checkedAt, List<Summary> items) {
	}

	record Opening(long id, String title, String location, boolean remote, String applyUrl, boolean fresherFriendly, boolean isNew,
			Integer score, Instant firstSeenAt) {
	}

	record Detail(Summary company, List<Opening> openings, List<Contact> contacts, Referral referral) {
	}

	private final CompanyCatalog catalog;

	private final JdbcClient jdbc;

	private final ProfileService profiles;

	CompanyService(CompanyCatalog catalog, JdbcClient jdbc, ProfileService profiles) {
		this.catalog = catalog;
		this.jdbc = jdbc;
		this.profiles = profiles;
	}

	private record Counts(int openings, int newToday, int fresher) {
	}

	/** Companies with the most fresher openings first, then the most new ones, then the link-only ones. */
	Overview overview() {
		Map<String, Counts> counts = new HashMap<>();
		jdbc.sql("""
				WITH b AS (%s)
				SELECT j.source, j.board, count(*) AS openings, count(*) FILTER (WHERE %s) AS fresh_today,
				       count(*) FILTER (WHERE j.fresher_friendly) AS fresher
				FROM jobs j JOIN b ON b.source = j.source AND b.board = j.board
				WHERE j.last_seen_at > b.latest - interval '6 hours' GROUP BY j.source, j.board
				""".formatted(BOARD_START, IS_NEW))
			.query(rs -> {
				counts.put(rs.getString(1) + ":" + rs.getString(2), new Counts(rs.getInt(3), rs.getInt(4), rs.getInt(5)));
			});
		var withContacts = jdbc.sql("SELECT DISTINCT company_id FROM company_contacts").query(String.class).set();
		List<Summary> items = new ArrayList<>();
		for (Company c : catalog.all()) {
			Counts n = counts.getOrDefault(c.source() + ":" + c.board(), new Counts(0, 0, 0));
			items.add(summary(c, n, withContacts.contains(c.id()) || !c.contacts().isEmpty()));
		}
		items.sort(Comparator.comparingInt(Summary::fresher).thenComparingInt(Summary::newToday).thenComparingInt(Summary::openings).reversed()
			.thenComparing(Summary::name, String.CASE_INSENSITIVE_ORDER));
		Instant checked = jdbc.sql("SELECT max(last_seen_at) FROM jobs WHERE board IS NOT NULL").query(Timestamp.class).optional()
			.map(Timestamp::toInstant).orElse(null);
		return new Overview(items.size(), items.stream().mapToInt(Summary::openings).sum(),
				items.stream().mapToInt(Summary::newToday).sum(), checked, items);
	}

	Detail detail(UUID userId, String id) {
		Company c = catalog.byId(id).orElseThrow(() -> new NotFoundException("Company not found."));
		List<Opening> openings = !c.live() ? List.of() : jdbc.sql("""
				WITH b AS (%s)
				SELECT j.id, j.title, j.location, j.remote, j.apply_url, j.fresher_friendly, (%s) AS is_new, m.score, j.first_seen_at
				FROM jobs j JOIN b ON b.source = j.source AND b.board = j.board
				LEFT JOIN job_matches m ON m.job_id = j.id AND m.user_id = ?
				WHERE j.source = ? AND j.board = ? AND j.last_seen_at > b.latest - interval '6 hours'
				ORDER BY j.fresher_friendly DESC, m.score DESC NULLS LAST, is_new DESC, j.first_seen_at DESC, j.id
				""".formatted(BOARD_START, IS_NEW)).params(userId, c.source(), c.board())
			.query((rs, n) -> new Opening(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getBoolean(4), rs.getString(5), rs.getBoolean(6),
					rs.getBoolean(7), rs.getObject(8) == null ? null : (int) Math.round(rs.getDouble(8) * 100), rs.getTimestamp(9).toInstant()))
			.list();
		// Stable sort: "Senior", "Lead", "Director" titles go last, whatever the feed says.
		openings = openings.stream().sorted(Comparator.comparing(o -> !o.fresherFriendly() && JobClassifier.seniorTitle(o.title()))).toList();
		List<Contact> contacts = new ArrayList<>(c.contacts());
		jdbc.sql("SELECT email, purpose, note, source_url FROM company_contacts WHERE company_id = ? ORDER BY purpose, email").param(id)
			.query((rs, n) -> new Contact(rs.getString(1), Purpose.valueOf(rs.getString(2)), rs.getString(3), rs.getString(4)))
			.list().stream().filter(x -> contacts.stream().noneMatch(y -> y.email().equals(x.email()))).forEach(contacts::add);
		contacts.sort(Comparator.comparing(Contact::purpose));
		Counts n = new Counts(openings.size(), (int) openings.stream().filter(Opening::isNew).count(),
				(int) openings.stream().filter(Opening::fresherFriendly).count());
		return new Detail(summary(c, n, !contacts.isEmpty()), openings, contacts, Referral.of(c.name(), profiles.findConfirmed(userId).orElse(null)));
	}

	/** Called by ingestion for each post of a catalog company, with the full text of the post. */
	public void recordContacts(Company c, String text, String postUrl) {
		for (Contact x : ContactExtractor.find(text, c.domain(), postUrl)) {
			jdbc.sql("""
					INSERT INTO company_contacts (company_id, email, purpose, note, source_url) VALUES (?, ?, ?, ?, ?)
					ON CONFLICT (company_id, email) DO UPDATE SET purpose = EXCLUDED.purpose, note = EXCLUDED.note,
					  source_url = EXCLUDED.source_url, seen_at = now()
					""").params(c.id(), x.email(), x.purpose().name(), x.note(), x.sourceUrl()).update();
		}
	}

	/** Addresses a company stopped publishing disappear here too. */
	public void forgetOldContacts() {
		jdbc.sql("DELETE FROM company_contacts WHERE seen_at < now() - interval '14 days'").update();
	}

	private static Summary summary(Company c, Counts n, boolean hasContacts) {
		return new Summary(c.id(), c.name(), c.careersUrl(), c.live(), n.openings(), n.newToday(), n.fresher(), hasContacts);
	}

}
