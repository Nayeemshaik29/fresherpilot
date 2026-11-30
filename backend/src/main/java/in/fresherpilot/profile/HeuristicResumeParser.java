package in.fresherpilot.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import in.fresherpilot.profile.ProfileData.Education;

/**
 * No-LLM fallback: keyword-based extraction. Used when no LLM key is set, the free quota is used up, or the provider
 * fails. Gets skills/cities/degrees right; the user fills in the rest on the review screen.
 */
@Component
class HeuristicResumeParser {

	private static final Pattern NAME_LINE = Pattern.compile("^[A-Za-z][A-Za-z.']+(?: [A-Za-z][A-Za-z.']+){1,3}$");

	private static final Pattern DEGREE = Pattern.compile(
			"(?i)\\b(B\\.?\\s?Tech|B\\.?E\\.?|M\\.?\\s?Tech|BCA|MCA|B\\.?\\s?Sc|M\\.?\\s?Sc|B\\.?\\s?Com|MBA|Diploma|Bachelor of [A-Za-z ]+|Master of [A-Za-z ]+)(?![a-z])");

	private static final Pattern YEAR_RANGE = Pattern.compile("((?:19|20)\\d{2})\\s*[-–to]+\\s*((?:19|20)\\d{2}|present)", Pattern.CASE_INSENSITIVE);

	ProfileData parse(String text) {
		String[] lines = text.split("\\n");
		String name = null;
		for (int i = 0; i < Math.min(lines.length, 5) && name == null; i++) {
			String l = lines[i].strip();
			if (NAME_LINE.matcher(l).matches() && !l.toLowerCase().contains("resume")) {
				name = l;
			}
		}
		List<Education> education = new ArrayList<>();
		for (String line : lines) {
			Matcher d = DEGREE.matcher(line);
			if (d.find() && education.size() < 4) {
				Matcher y = YEAR_RANGE.matcher(line);
				Integer start = null;
				Integer end = null;
				if (y.find()) {
					start = Integer.valueOf(y.group(1));
					end = y.group(2).matches("\\d{4}") ? Integer.valueOf(y.group(2)) : null;
				}
				education.add(new Education(d.group(1).strip(), null, null, start, end, null));
			}
		}
		boolean intern = text.toLowerCase().contains("intern");
		return new ProfileData(name, null, intern ? "INTERN" : "FRESHER", SkillCatalog.findIn(text), List.of(),
				CityCatalog.findIn(text), List.of(), education, List.of());
	}

}
