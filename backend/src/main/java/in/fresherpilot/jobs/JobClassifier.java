package in.fresherpilot.jobs;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import in.fresherpilot.profile.CityCatalog;
import in.fresherpilot.profile.SkillCatalog;

/** Rule-based tagging (no LLM): skills, minimum experience, fresher-friendliness and India eligibility. */
public final class JobClassifier {

	private static final Pattern SENIOR = Pattern.compile(
			"(?i)\\b(senior|sr\\.?|lead|staff|principal|manager|head|director|architect|vp|avp|chief|expert)\\b");

	private static final Pattern JUNIOR = Pattern.compile(
			"(?i)\\b(intern|internship|trainee|graduate|freshers?|junior|jr\\.?|entry[- ]level|apprentice|campus|associate (?:software )?(?:engineer|developer)|sde[- ]?(?:1|i)|(?:engineer|developer|analyst)[- ](?:1|i))\\b");

	private static final Pattern FRESHER_TEXT = Pattern.compile(
			"(?i)\\b(freshers?|0\\s*(?:-|–|to)\\s*[12]\\s*(?:years?|yrs?)|recent graduates?|new grads?|campus hir(?:e|ing)|graduate program(?:me)?|no prior experience)\\b");

	/** "2+ years of experience", "3-5 yrs exp", "experience: 4 years". */
	private static final Pattern YEARS = Pattern.compile(
			"(?i)(?:(\\d{1,2})\\s*\\+?\\s*(?:(?:-|–|to)\\s*\\d{1,2}\\s*)?(?:years?|yrs?)(?:\\s+of)?(?:\\s+[a-z/-]+){0,3}?\\s+(?:experience|exp\\b))"
					+ "|(?:(?:experience|exp)[^.\\n]{0,25}?(\\d{1,2})\\s*\\+?\\s*(?:(?:-|–|to)\\s*\\d{1,2}\\s*)?(?:years?|yrs?))");

	private static final Pattern REMOTE_INDIA_OK = Pattern.compile("(?i)\\b(india|asia|apac|worldwide|anywhere|global)\\b");

	private JobClassifier() {
	}

	record Tags(List<String> skills, Integer minYears, boolean fresherFriendly) {
	}

	static Tags classify(String title, String plainDescription) {
		String text = title + "\n" + plainDescription;
		List<String> skills = SkillCatalog.findIn(text);
		if (skills.size() > 25) {
			skills = skills.subList(0, 25);
		}
		Integer minYears = minYears(plainDescription);
		boolean senior = SENIOR.matcher(title).find();
		boolean juniorTitle = JUNIOR.matcher(title).find();
		boolean fresher = !senior && (juniorTitle || FRESHER_TEXT.matcher(plainDescription).find()
				|| (minYears != null && minYears <= 1));
		if (minYears != null && minYears >= 3) {
			fresher = false;
		}
		return new Tags(skills, minYears, fresher);
	}

	/** Senior, lead, manager... by title alone. */
	public static boolean seniorTitle(String title) {
		return SENIOR.matcher(title).find();
	}

	static Integer minYears(String text) {
		Matcher m = YEARS.matcher(text);
		Integer min = null;
		while (m.find()) {
			String g = m.group(1) != null ? m.group(1) : m.group(2);
			int y = Integer.parseInt(g);
			if (y <= 15 && (min == null || y < min)) {
				min = y;
			}
		}
		return min;
	}

	/** Keep jobs located in India, or remote roles open to candidates in India. */
	public static boolean indiaEligible(RawJob job) {
		String loc = job.location() == null ? "" : job.location().toLowerCase(Locale.ROOT);
		if (loc.contains("india") || CityCatalog.findIn(loc).stream().anyMatch(c -> !c.equals("Remote"))) {
			return true;
		}
		if (job.remote()) {
			String region = (job.remoteRegion() == null ? "" : job.remoteRegion()) + " " + loc;
			return REMOTE_INDIA_OK.matcher(region).find();
		}
		return false;
	}

}
