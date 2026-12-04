package in.fresherpilot.companies;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import in.fresherpilot.profile.ProfileData;
import in.fresherpilot.profile.ProfileData.Education;

/**
 * Who to ask for a referral, as LinkedIn people searches the user opens in their own account. We never fetch LinkedIn
 * and never store anyone's name: LinkedIn's terms forbid scraping, and people there haven't agreed to be listed here.
 *
 * @param note fits LinkedIn's 200-character limit for a connection note on free accounts
 */
record Referral(List<Search> searches, String note, String message) {

	enum Who {

		ALUMNI, TEAM, RECRUITERS, CAMPUS

	}

	record Search(Who who, String url) {
	}

	static Referral of(String company, ProfileData p) {
		Education edu = p == null || p.education() == null ? null
				: p.education().stream().max(Comparator.comparing(e -> e.endYear() == null ? 0 : e.endYear())).orElse(null);
		String college = edu == null ? null : blankToNull(edu.institution());
		String role = p == null || p.targetRoles() == null || p.targetRoles().isEmpty() ? "Software Engineer" : p.targetRoles().getFirst();
		String name = p == null || blankToNull(p.fullName()) == null ? "[your name]" : p.fullName().strip().split("\\s+")[0];

		List<Search> searches = new ArrayList<>();
		if (college != null) {
			searches.add(new Search(Who.ALUMNI, people(company, college)));
		}
		searches.add(new Search(Who.TEAM, people(company, role)));
		searches.add(new Search(Who.RECRUITERS, people(company, "technical recruiter India")));
		searches.add(new Search(Who.CAMPUS, people(company, "campus hiring India")));

		String from = college == null ? "" : " from " + college;
		String note = "Hi [their name], I'm %s, a fresher%s. I'd like to apply for %s roles at %s. Could I ask you two quick questions about your team?";
		String shortNote = note.formatted(name, from, role, company);
		if (shortNote.length() > 200) {
			shortNote = note.formatted(name, "", role, company);
		}
		if (shortNote.length() > 200) {
			shortNote = "Hi [their name], I'm a fresher hoping to join %s. Could I ask you two quick questions about your team?".formatted(company);
		}
		String skills = p == null || p.skills() == null || p.skills().isEmpty() ? "[your top 3 skills]"
				: String.join(", ", p.skills().subList(0, Math.min(3, p.skills().size())));
		String message = """
				Hi [their name], thank you for connecting.

				I'm %s, a fresher%s. I found this opening at %s: [paste the job link]. I've worked with %s, and my best project is [one line about it].

				If you think I could be a fit, would you be open to referring me? I can send my resume and a short summary to make it easy. If not, I'd still value any advice.

				Thank you,
				%s""".formatted(name, from, company, skills, name);
		return new Referral(List.copyOf(searches), shortNote, message);
	}

	private static String people(String company, String words) {
		return "https://www.linkedin.com/search/results/people/?keywords="
				+ URLEncoder.encode(company + " " + words, StandardCharsets.UTF_8).replace("+", "%20");
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}

}
