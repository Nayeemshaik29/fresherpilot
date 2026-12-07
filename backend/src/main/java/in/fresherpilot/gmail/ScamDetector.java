package in.fresherpilot.gmail;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Rule-based job-scam check. Deliberately no LLM: an email can't talk its way out of a warning, and it costs nothing.
 * Each signal adds points; reasons are written in simple English for the user.
 */
@Component
public class ScamDetector {

	public enum Risk {

		NONE, LOW, MEDIUM, HIGH

	}

	/** Raw email fields. authResults = Authentication-Results / ARC headers (may be null). */
	public record EmailInput(String from, String replyTo, String subject, String body, String authResults) {
	}

	public record Report(Risk risk, int score, List<String> reasons) {
	}

	private static final Pattern FEE = Pattern.compile(
			"(?i)\\b(registration|security|training|processing|joining|onboarding|verification|refundable|interview|document(?:ation)?)\\s+(fee|fees|deposit|charges?|amount)\\b"
					+ "|\\b(pay|deposit|transfer)\\b[^.\\n]{0,40}(₹|rs\\.?|inr|rupees)\\s*\\d"
					+ "|(₹|rs\\.?|inr)\\s*\\d[\\d,]*[^.\\n]{0,40}\\b(fee|deposit|refundable|pay)\\b"
					+ "|\\blaptop\\s+(deposit|security)\\b");

	private static final Pattern PAY_APPS = Pattern.compile("(?i)\\b(upi|gpay|google pay|phonepe|paytm)\\b[^.\\n]{0,40}\\b(pay|send|transfer|id)\\b");

	private static final Pattern MESSENGER = Pattern.compile("(?i)\\b(whats\\s?app|wa\\.me|telegram|t\\.me)\\b");

	/** An invitation to carry on in a chat app. Merely naming the app (say, in a job description) must not match. */
	private static final Pattern MESSENGER_INVITE = Pattern.compile(
			"(?i)\\b(?:wa\\.me|t\\.me)/[\\w+]"
					+ "|\\bjoin\\s+(?:(?:our|the|this|my|a)\\s+)?(?:(?:official|hr|recruitment|hiring|company|interview|placement|job)\\s+){0,2}(?:whats\\s?app|telegram)\\s+(?:group|channel)\\b"
					+ "|\\bjoin\\s+(?:us|(?:(?:our|the|this)\\s+)?(?:group|channel))\\s+(?:on|in)\\s+(?:whats\\s?app|telegram)\\b"
					+ "|\\b(?:message|msg|text|ping|contact|dm|whats\\s?app|reach(?:\\s+out\\s+to)?|chat\\s+with|connect\\s+with)\\s+(?:me|us|(?:(?:our|the)\\s+)?(?:hr|recruiter|manager|hiring\\s+(?:manager|team))(?:\\s+(?:manager|team|executive))?)\\s+(?:on|via|at|over|through|in)\\s+(?:whats\\s?app|telegram)\\b"
					+ "|\\b(?:send|share|submit|forward)\\s+(?:(?:me|us)\\s+)?your\\s+(?:resume|cv|details|documents?|profile)\\s+(?:on|via|to|over|through)\\s+(?:(?:our|my)\\s+)?(?:whats\\s?app|telegram)\\b"
					+ "|\\b(?:interview|next\\s+round)\\s+(?:will\\s+be|is)\\s+(?:conducted|held|taken|done)\\s+(?:on|via|over|through)\\s+(?:whats\\s?app|telegram)\\b");

	private static final Pattern PHONE = Pattern.compile("(\\+?91[\\s-]?)?\\b[6-9]\\d{4}[\\s-]?\\d{5}\\b");

	private static final Pattern HR_WORDS = Pattern.compile("(?i)\\b(hr|human resources?|recruit(?:er|ment|ing)|talent|hiring|placement)\\b");

	private static final Pattern NO_INTERVIEW = Pattern.compile(
			"(?i)\\b(without (any )?interview|no interview|direct (selection|joining)|guaranteed (job|placement)|100% (job|placement)|selected for the (post|position) without)\\b");

	private static final Pattern URGENT = Pattern.compile(
			"(?i)\\b(within (24|48) hours|immediately|urgent(ly)?|limited (seats|slots)|last date (is )?today|offer (will )?expire)\\b");

	private static final Pattern PERSONAL_DATA = Pattern.compile(
			"(?i)\\b(aadhaa?r|pan card|bank account (number|details)|account number|ifsc|otp|password|cvv|debit card|credit card)\\b");

	private static final Pattern SHORT_LINK = Pattern.compile("(?i)\\b(bit\\.ly|tinyurl\\.com|t\\.co|cutt\\.ly|rb\\.gy|is\\.gd|shorturl\\.at)/");

	private static final Pattern AUTH_FAIL = Pattern.compile("(?i)\\b(spf=(fail|softfail)|dkim=fail|dmarc=fail)\\b");

	static final int NEW_DOMAIN_DAYS = 180;

	private final DomainAgeLookup domainAge;

	public ScamDetector(DomainAgeLookup domainAge) {
		this.domainAge = domainAge;
	}

	public Report analyze(EmailInput e) {
		String text = (nz(e.subject()) + "\n" + nz(e.body()));
		String lower = text.toLowerCase(Locale.ROOT);
		String fromAddr = Domains.address(e.from());
		String fromDomain = Domains.domainOf(fromAddr);
		String fromReg = Domains.registrable(fromDomain);
		String replyReg = Domains.registrable(Domains.domainOf(Domains.address(e.replyTo())));
		String fromName = nz(Domains.displayName(e.from()));

		int score = 0;
		List<String> reasons = new ArrayList<>();
		if (FEE.matcher(text).find() || PAY_APPS.matcher(text).find()) {
			score += 3;
			reasons.add("Asks you to pay money (a fee or deposit). Real employers never charge freshers to apply or join.");
		}
		if (PERSONAL_DATA.matcher(text).find()) {
			score += 2;
			reasons.add("Asks for Aadhaar, PAN, bank details, OTP or passwords. Never share these over email.");
		}
		if (MESSENGER_INVITE.matcher(text).find() || (MESSENGER.matcher(text).find() && PHONE.matcher(text).find())) {
			score += 2;
			reasons.add("Wants to move the conversation to WhatsApp or Telegram.");
		}
		if (Domains.isFreeMail(fromDomain) && (HR_WORDS.matcher(fromName).find() || HR_WORDS.matcher(lower).find())) {
			score += 2;
			reasons.add("Claims to be a company HR/recruiter but writes from a free email address (" + fromDomain + ").");
		}
		if (replyReg != null && fromReg != null && !replyReg.equals(fromReg)) {
			score += 2;
			reasons.add("Replies would go to a different domain (" + replyReg + ") than the sender's (" + fromReg + ").");
		}
		if (e.authResults() != null && AUTH_FAIL.matcher(e.authResults()).find()) {
			score += 2;
			reasons.add("The email failed sender checks (SPF/DKIM/DMARC). The sender may be faked.");
		}
		if (NO_INTERVIEW.matcher(text).find()) {
			score += 2;
			reasons.add("Promises a job without an interview.");
		}
		if (URGENT.matcher(text).find()) {
			score += 1;
			reasons.add("Pushes you to act urgently.");
		}
		if (SHORT_LINK.matcher(text).find()) {
			score += 1;
			reasons.add("Uses a shortened link that hides where it goes.");
		}
		if (fromReg != null && !Domains.isFreeMail(fromDomain)) {
			var age = domainAge.ageDays(fromReg);
			if (age.isPresent() && age.get() < NEW_DOMAIN_DAYS) {
				score += 2;
				reasons.add("The sender's domain " + fromReg + " was created only " + age.get() + " days ago.");
			}
		}
		Risk risk = score >= 5 ? Risk.HIGH : score >= 3 ? Risk.MEDIUM : score >= 1 ? Risk.LOW : Risk.NONE;
		return new Report(risk, score, List.copyOf(reasons));
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

}
