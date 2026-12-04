package in.fresherpilot.companies;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import in.fresherpilot.companies.CompanyCatalog.Contact;
import in.fresherpilot.companies.CompanyCatalog.Purpose;

/**
 * Finds hiring-team mailboxes in a company's own job post. Keeps only shared mailboxes on the company's own domain: a
 * named person's address is personal data, and an address on any other domain is what job scams use.
 */
public final class ContactExtractor {

	private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._+-]{1,64}@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+");

	/** "hr", "careers", "ta-ops", "wwrecruitingteam"... */
	private static final Pattern TEAM = Pattern.compile(
			"(^|[._+-])(hr|ta|jobs?|resumes?|cv|campus|people)([._+-]|$)|career|recruit|talent|hiring|accommodation|accessib|internship|humanresources");

	private static final Pattern ACCESSIBILITY = Pattern.compile("(?i)accommodation|accomodation|disabilit|accessib");

	private static final Pattern VERIFY = Pattern.compile("(?i)\\bscams?\\b|fraud|suspicious|authentic|legitimate|impersonat|phishing");

	private ContactExtractor() {
	}

	public static List<Contact> find(String text, String domain, String sourceUrl) {
		List<Contact> out = new ArrayList<>();
		Matcher m = EMAIL.matcher(text);
		while (m.find()) {
			String email = m.group().toLowerCase(Locale.ROOT);
			String mailbox = email.substring(0, email.indexOf('@'));
			String host = email.substring(email.indexOf('@') + 1);
			boolean own = host.equals(domain) || host.endsWith("." + domain);
			if (!own || !TEAM.matcher(mailbox).find() || out.stream().anyMatch(c -> c.email().equals(email))) {
				continue;
			}
			String note = sentence(text, m.start(), m.end());
			String context = mailbox + " " + text.substring(Math.max(0, m.start() - 350), m.start());
			Purpose purpose = ACCESSIBILITY.matcher(mailbox + " " + note).find() ? Purpose.ACCESSIBILITY
					: VERIFY.matcher(context).find() ? Purpose.VERIFY
					: ACCESSIBILITY.matcher(context).find() ? Purpose.ACCESSIBILITY : Purpose.APPLY;
			out.add(new Contact(email, purpose, note, sourceUrl));
		}
		return out;
	}

	/** The sentence the company wrote around the address, so users see what it is for. */
	private static String sentence(String text, int start, int end) {
		int from = Math.max(text.lastIndexOf(". ", start), Math.max(text.lastIndexOf("\n", start), Math.max(text.lastIndexOf("! ", start), text.lastIndexOf("? ", start))));
		from = Math.max(from < 0 ? 0 : from + 1, start - 260);
		int dot = text.indexOf(". ", end);
		int line = text.indexOf("\n", end);
		int to = Math.min(dot < 0 ? text.length() : dot + 1, line < 0 ? text.length() : line);
		return text.substring(from, Math.min(to, end + 120)).replaceAll("\\s+", " ").strip();
	}

}
