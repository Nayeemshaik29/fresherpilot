package in.fresherpilot.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import in.fresherpilot.profile.CityCatalog;
import in.fresherpilot.profile.ProfileData;

/**
 * Scores one job for one profile, 0..1. Pure function, no I/O.
 * <pre>
 * with embeddings:    0.35 skills + 0.25 semantic + 0.15 role + 0.10 location + 0.15 fresher-fit
 * without embeddings: 0.50 skills + 0.20 role + 0.12 location + 0.18 fresher-fit
 * </pre>
 * Freshers/interns never see jobs needing 3+ years or senior titles.
 */
final class MatchScorer {

	static final int MAX_MISSING = 5;

	private static final Set<String> ROLE_STOPWORDS = Set.of("developer", "engineer", "software", "junior", "senior",
			"intern", "fresher", "trainee", "associate", "the", "and", "for");

	/** Common to almost every tech job: they help the score but can't create a match alone. */
	static final Set<String> GENERIC = Set.of("data structures & algorithms", "oop", "agile", "git", "github", "excel",
			"jira", "postman", "linux", "dbms", "operating systems", "computer networks", "system design", "ci/cd");

	private MatchScorer() {
	}

	record Candidate(long jobId, String title, String location, boolean remote, List<String> skills,
			boolean fresherFriendly, Integer minYears, Double similarity) {
	}

	record Match(long jobId, double score, List<String> matchedSkills, List<String> missingSkills, String reason) {
	}

	static Optional<Match> score(ProfileData profile, Candidate job) {
		boolean early = !"EXPERIENCED".equals(profile.experienceLevel());
		boolean tooSenior = (job.minYears() != null && job.minYears() >= 3)
				|| (!job.fresherFriendly() && JobClassifierAccess.seniorTitle(job.title()));
		if (early && tooSenior) {
			return Optional.empty();
		}

		Set<String> mine = profile.skills().stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
		List<String> matched = new ArrayList<>();
		List<String> missing = new ArrayList<>();
		for (String s : job.skills()) {
			if (mine.contains(s.toLowerCase(Locale.ROOT))) {
				matched.add(s);
			}
			else if (missing.size() < MAX_MISSING) {
				missing.add(s);
			}
		}
		// Denominator is at least 3, so a job listing one or two skills can't hit full marks on a single overlap.
		double skillScore = job.skills().isEmpty() ? 0.3
				: Math.min(1.0, matched.size() / (double) Math.max(3, Math.min(job.skills().size(), 6)));
		boolean coreOverlap = matched.stream().anyMatch(s -> !GENERIC.contains(s.toLowerCase(Locale.ROOT)));

		String title = job.title().toLowerCase(Locale.ROOT);
		String roleHit = profile.targetRoles().stream()
			.filter(r -> roleWords(r).stream().anyMatch(title::contains))
			.findFirst()
			.orElse(null);
		double roleScore = roleHit != null ? 1 : 0;

		String cityHit = cityHit(profile.preferredCities(), job.location());
		double locScore = job.remote() || cityHit != null ? 1 : (profile.preferredCities().isEmpty() ? 0.5 : 0);

		double fresherScore = job.fresherFriendly() ? 1 : (job.minYears() == null ? 0.4 : 0);
		if (!early) {
			fresherScore = 0.6;
		}

		Double sim = job.similarity();
		double score;
		if (sim != null) {
			double semantic = Math.max(0, Math.min(1, (sim - 0.5) / 0.4));
			score = 0.35 * skillScore + 0.25 * semantic + 0.15 * roleScore + 0.10 * locScore + 0.15 * fresherScore;
			if (!coreOverlap && roleHit == null && semantic < 0.6) {
				return Optional.empty();
			}
		}
		else {
			score = 0.50 * skillScore + 0.20 * roleScore + 0.12 * locScore + 0.18 * fresherScore;
			if (!coreOverlap && roleHit == null) {
				return Optional.empty();
			}
		}

		List<String> parts = new ArrayList<>();
		if (!matched.isEmpty()) {
			parts.add("Uses " + String.join(", ", matched.subList(0, Math.min(3, matched.size()))));
		}
		if (job.fresherFriendly()) {
			parts.add("Fresher-friendly");
		}
		if (job.remote()) {
			parts.add("Remote");
		}
		else if (cityHit != null) {
			parts.add("In " + cityHit);
		}
		if (roleHit != null) {
			parts.add("Fits your goal: " + roleHit);
		}
		String reason = parts.isEmpty() ? "Related to your profile" : String.join(" · ", parts);
		return Optional.of(new Match(job.jobId(), round(score), matched, missing, reason.length() > 300 ? reason.substring(0, 300) : reason));
	}

	private static List<String> roleWords(String role) {
		return List.of(role.toLowerCase(Locale.ROOT).split("[^a-z0-9+#.]+")).stream()
			.filter(w -> w.length() >= 2 && !ROLE_STOPWORDS.contains(w))
			.toList();
	}

	private static String cityHit(List<String> cities, String location) {
		if (location == null) {
			return null;
		}
		String loc = location.toLowerCase(Locale.ROOT);
		for (String c : cities) {
			if (!c.equals("Remote") && CityCatalog.spellingsOf(c).stream().anyMatch(loc::contains)) {
				return c;
			}
		}
		return null;
	}

	private static double round(double d) {
		return Math.round(d * 1000) / 1000.0;
	}

	/** Small bridge so the scorer reuses the classifier's senior-title rule. */
	static final class JobClassifierAccess {

		private static final java.util.regex.Pattern SENIOR = java.util.regex.Pattern.compile(
				"(?i)\\b(senior|sr\\.?|lead|staff|principal|manager|head|director|architect|vp|avp|chief)\\b");

		static boolean seniorTitle(String title) {
			return SENIOR.matcher(title).find();
		}

	}

}
