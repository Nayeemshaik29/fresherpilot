package in.fresherpilot.profile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import in.fresherpilot.profile.ProfileData.Education;
import in.fresherpilot.profile.ProfileData.Experience;
import in.fresherpilot.profile.ProfileData.Project;

/**
 * Cleans profile data from any source (LLM output is untrusted; user input may be messy): trims, drops blanks,
 * de-duplicates case-insensitively, canonicalises skill names and enforces the same size limits as validation.
 */
final class ProfileNormalizer {

	private static final Set<String> LEVELS = Set.of("FRESHER", "INTERN", "EXPERIENCED");

	private ProfileNormalizer() {
	}

	static ProfileData normalize(ProfileData in) {
		String level = in.experienceLevel() == null ? null : in.experienceLevel().trim().toUpperCase(Locale.ROOT);
		return new ProfileData(
				text(in.fullName(), 200),
				text(in.headline(), 300),
				level != null && LEVELS.contains(level) ? level : "FRESHER",
				strings(in.skills(), 60, 60, SkillCatalog::canonical),
				strings(in.targetRoles(), 10, 100, Function.identity()),
				strings(in.preferredCities(), 10, 60, CityCatalog::canonical),
				list(in.projects(), 15).stream()
					.filter(p -> p != null && text(p.name(), 150) != null)
					.map(p -> new Project(text(p.name(), 150), text(p.description(), 600),
							strings(p.techStack(), 20, 60, SkillCatalog::canonical), url(p.url())))
					.toList(),
				list(in.education(), 8).stream()
					.filter(Objects::nonNull)
					.map(e -> new Education(text(e.degree(), 150), text(e.field(), 150), text(e.institution(), 200),
							year(e.startYear()), year(e.endYear()), text(e.score(), 40)))
					.filter(e -> e.degree() != null || e.institution() != null)
					.toList(),
				list(in.experience(), 10).stream()
					.filter(Objects::nonNull)
					.map(x -> new Experience(text(x.title(), 150), text(x.company(), 150), text(x.duration(), 40),
							text(x.summary(), 600)))
					.filter(x -> x.title() != null || x.company() != null)
					.toList());
	}

	static String text(String s, int max) {
		if (s == null) {
			return null;
		}
		String t = s.strip().replaceAll("\\s+", " ");
		if (t.isEmpty()) {
			return null;
		}
		return t.length() > max ? t.substring(0, max) : t;
	}

	private static List<String> strings(List<String> in, int maxItems, int maxLen, Function<String, String> canon) {
		Map<String, String> seen = new LinkedHashMap<>();
		for (String s : list(in, Integer.MAX_VALUE)) {
			String t = text(s, maxLen);
			if (t == null) {
				continue;
			}
			String c = canon.apply(t);
			seen.putIfAbsent(c.toLowerCase(Locale.ROOT), c);
			if (seen.size() == maxItems) {
				break;
			}
		}
		return new ArrayList<>(seen.values());
	}

	private static <T> List<T> list(List<T> in, int max) {
		if (in == null) {
			return List.of();
		}
		return in.size() > max ? in.subList(0, max) : in;
	}

	private static Integer year(Integer y) {
		return y != null && y >= 1980 && y <= 2040 ? y : null;
	}

	private static String url(String u) {
		String t = text(u, 300);
		if (t == null) {
			return null;
		}
		if (t.startsWith("http://") || t.startsWith("https://")) {
			return t;
		}
		// "github.com/x" from resumes → https; anything else (javascript:, data:) is dropped.
		return t.matches("^[a-zA-Z0-9.-]+\\.[a-z]{2,}(/.*)?$") ? "https://" + t : null;
	}

}
