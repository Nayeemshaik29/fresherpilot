package in.fresherpilot.profile;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Indian IT hubs with common alternate spellings, so "Bangalore" and "Bengaluru" are one city. */
public final class CityCatalog {

	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	static {
		add("Bengaluru", "bangalore", "bengaluru", "blr");
		add("Hyderabad", "hyderabad", "secunderabad");
		add("Chennai", "chennai", "madras");
		add("Pune", "pune");
		add("Mumbai", "mumbai", "bombay", "navi mumbai", "thane");
		add("Delhi NCR", "delhi", "new delhi", "delhi ncr", "ncr");
		add("Noida", "noida", "greater noida");
		add("Gurugram", "gurugram", "gurgaon");
		add("Kolkata", "kolkata", "calcutta");
		add("Ahmedabad", "ahmedabad");
		add("Kochi", "kochi", "cochin");
		add("Thiruvananthapuram", "thiruvananthapuram", "trivandrum");
		add("Coimbatore", "coimbatore");
		add("Chandigarh", "chandigarh", "mohali");
		add("Jaipur", "jaipur");
		add("Indore", "indore");
		add("Visakhapatnam", "visakhapatnam", "vizag");
		add("Vijayawada", "vijayawada");
		add("Bhubaneswar", "bhubaneswar");
		add("Mysuru", "mysore", "mysuru");
		add("Nagpur", "nagpur");
		add("Remote", "remote", "work from home", "wfh");
	}

	private CityCatalog() {
	}

	/** All spellings (lowercase) that map to this canonical city, including the canonical name itself. */
	public static List<String> spellingsOf(String canonical) {
		String c = canonical(canonical);
		return ALIASES.entrySet().stream().filter(e -> e.getValue().equals(c)).map(Map.Entry::getKey).toList();
	}

	private static void add(String canonical, String... aliases) {
		ALIASES.put(canonical.toLowerCase(Locale.ROOT), canonical);
		for (String a : aliases) {
			ALIASES.put(a, canonical);
		}
	}

	public static String canonical(String city) {
		return ALIASES.getOrDefault(city.strip().toLowerCase(Locale.ROOT), city.strip());
	}

	public static List<String> findIn(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		Set<String> found = new LinkedHashSet<>();
		ALIASES.forEach((alias, canon) -> {
			if (Pattern.compile("\\b" + Pattern.quote(alias) + "\\b").matcher(lower).find()) {
				found.add(canon);
			}
		});
		return List.copyOf(found);
	}

}
