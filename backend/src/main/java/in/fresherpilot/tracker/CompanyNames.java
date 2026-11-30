package in.fresherpilot.tracker;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Fuzzy company matching between job posts and recruiter emails ("Acme Technologies Pvt. Ltd." ≈ "Acme"). */
final class CompanyNames {

	private static final Pattern SUFFIXES = Pattern.compile(
			"(?i)\\b(private|pvt|limited|ltd|llp|llc|inc|incorporated|corp|corporation|co|company|technologies|technology|tech|solutions|software|services|systems|labs|global|india|group|careers?|jobs|talent|hiring|recruit(ing|ment)?|team|hr|job board)\\b\\.?");

	private static final Set<String> GENERIC = Set.of("", "the", "and", "noreply", "no-reply", "notifications", "mail");

	private CompanyNames() {
	}

	/** "Acme Technologies Pvt. Ltd." → "acme". */
	static String normalize(String name) {
		if (name == null) {
			return "";
		}
		String s = SUFFIXES.matcher(name.toLowerCase(Locale.ROOT)).replaceAll(" ");
		s = s.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip();
		return GENERIC.contains(s) ? "" : s;
	}

	/** True when both sides name the same company (≥3 chars, one contains the other), or the domain carries the name. */
	static boolean matches(String trackedCompany, String emailCompany, String emailDomain) {
		String a = normalize(trackedCompany);
		if (a.length() < 3) {
			return false;
		}
		String b = normalize(emailCompany);
		if (b.length() >= 3 && (a.contains(b) || b.contains(a))) {
			return true;
		}
		if (emailDomain != null) {
			String label = emailDomain.toLowerCase(Locale.ROOT).split("\\.")[0].replaceAll("[^a-z0-9]", "");
			String compact = a.replace(" ", "");
			return label.length() >= 3 && (label.equals(compact) || label.contains(compact));
		}
		return false;
	}

}
