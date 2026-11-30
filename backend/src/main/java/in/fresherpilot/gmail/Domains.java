package in.fresherpilot.gmail;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Email-address and domain helpers. */
final class Domains {

	static final Set<String> FREE_MAIL = Set.of("gmail.com", "googlemail.com", "yahoo.com", "yahoo.co.in", "yahoo.in",
			"outlook.com", "hotmail.com", "live.com", "rediffmail.com", "aol.com", "icloud.com", "protonmail.com",
			"proton.me", "zoho.com", "mail.com", "gmx.com", "yandex.com");

	private static final Set<String> TWO_PART_TLDS = Set.of("co.in", "org.in", "net.in", "ac.in", "gov.in", "firm.in",
			"gen.in", "ind.in", "co.uk", "org.uk", "com.au", "co.jp", "com.sg", "com.br");

	private static final Pattern ADDRESS = Pattern.compile("([A-Za-z0-9._%+'-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");

	private Domains() {
	}

	/** Extracts the bare address from "Name &lt;a@b.com&gt;" or returns null. */
	static String address(String header) {
		if (header == null) {
			return null;
		}
		Matcher m = ADDRESS.matcher(header);
		String last = null;
		while (m.find()) {
			last = m.group(1);
		}
		return last == null ? null : last.toLowerCase(Locale.ROOT);
	}

	/** "Infosys HR &lt;hr@x.com&gt;" → "Infosys HR". */
	static String displayName(String header) {
		if (header == null) {
			return null;
		}
		int lt = header.indexOf('<');
		String name = (lt > 0 ? header.substring(0, lt) : "").replace("\"", "").strip();
		return name.isEmpty() ? null : name;
	}

	static String domainOf(String address) {
		if (address == null || !address.contains("@")) {
			return null;
		}
		return address.substring(address.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
	}

	/** mail.hr.infosys.com → infosys.com; jobs.tcs.co.in → tcs.co.in. */
	static String registrable(String domain) {
		if (domain == null) {
			return null;
		}
		String[] parts = domain.toLowerCase(Locale.ROOT).split("\\.");
		if (parts.length <= 2) {
			return domain.toLowerCase(Locale.ROOT);
		}
		String lastTwo = parts[parts.length - 2] + "." + parts[parts.length - 1];
		int keep = TWO_PART_TLDS.contains(lastTwo) ? 3 : 2;
		return String.join(".", java.util.Arrays.copyOfRange(parts, parts.length - keep, parts.length));
	}

	static boolean isFreeMail(String domain) {
		return domain != null && FREE_MAIL.contains(domain.toLowerCase(Locale.ROOT));
	}

}
