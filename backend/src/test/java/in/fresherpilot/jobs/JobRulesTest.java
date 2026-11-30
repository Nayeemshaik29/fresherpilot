package in.fresherpilot.jobs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import in.fresherpilot.common.HtmlText;
import in.fresherpilot.jobs.MatchScorer.Candidate;
import in.fresherpilot.jobs.MatchScorer.Match;
import in.fresherpilot.profile.ProfileData;

class JobRulesTest {

	@Test
	void htmlBecomesPlainTextWithoutTagsOrScripts() {
		String greenhouseEscaped = "&lt;div&gt;&lt;strong&gt;About&lt;/strong&gt; us&lt;/div&gt;&lt;ul&gt;&lt;li&gt;Java&lt;/li&gt;&lt;li&gt;SQL &amp;amp; Git&lt;/li&gt;&lt;/ul&gt;&lt;script&gt;alert(1)&lt;/script&gt;";
		String text = HtmlText.toPlain(greenhouseEscaped);
		assertThat(text).contains("About us").contains("• Java").contains("• SQL & Git")
			.doesNotContain("<").doesNotContain("alert");
		assertThat(HtmlText.toPlain("<p>One</p><p>Two<br>Three</p>")).isEqualTo("One\nTwo\nThree");
	}

	@Test
	void classifiesFresherFriendlyAndSeniorRoles() {
		assertThat(JobClassifier.classify("Junior Java Developer", "Java, Spring Boot.").fresherFriendly()).isTrue();
		assertThat(JobClassifier.classify("Software Engineer", "Freshers welcome! Python and SQL.").fresherFriendly()).isTrue();
		assertThat(JobClassifier.classify("Backend Engineer", "Requires 0-1 years of experience in Go.").fresherFriendly()).isTrue();
		JobClassifier.Tags senior = JobClassifier.classify("Senior Java Developer", "Java");
		assertThat(senior.fresherFriendly()).isFalse();
		JobClassifier.Tags exp = JobClassifier.classify("Software Engineer", "You have 3-5 years of experience with React.");
		assertThat(exp.minYears()).isEqualTo(3);
		assertThat(exp.fresherFriendly()).isFalse();
		assertThat(JobClassifier.classify("SDE 1", "Experience: 1+ years. Java").fresherFriendly()).isTrue();
		assertThat(JobClassifier.minYears("We were founded 10 years ago. Minimum 2 years of experience in SQL.")).isEqualTo(2);
		assertThat(JobClassifier.classify("Intern", "React, Node.js, Docker").skills()).containsExactly("React", "Node.js", "Docker");
	}

	@Test
	void keepsOnlyIndiaOrIndiaOpenRemoteJobs() {
		assertThat(JobClassifier.indiaEligible(raw("Bengaluru, Karnataka", false, null))).isTrue();
		assertThat(JobClassifier.indiaEligible(raw("Gurgaon", false, null))).isTrue();
		assertThat(JobClassifier.indiaEligible(raw("London, UK", false, null))).isFalse();
		assertThat(JobClassifier.indiaEligible(raw("Remote", true, "Worldwide"))).isTrue();
		assertThat(JobClassifier.indiaEligible(raw("Remote", true, "USA only"))).isFalse();
		assertThat(JobClassifier.indiaEligible(raw("Remote - APAC", true, null))).isTrue();
	}

	private static final ProfileData FRESHER = new ProfileData("Ravi", null, "FRESHER",
			List.of("Java", "Spring Boot", "SQL"), List.of("Java Developer"), List.of("Hyderabad"), List.of(), List.of(), List.of());

	@Test
	void scoresSkillOverlapAndExplainsWhy() {
		Match m = MatchScorer.score(FRESHER, new Candidate(1, "Junior Java Developer", "Hyderabad, India", false,
				List.of("Java", "Spring Boot", "Docker", "Kubernetes"), true, 0, null)).orElseThrow();
		assertThat(m.matchedSkills()).containsExactly("Java", "Spring Boot");
		assertThat(m.missingSkills()).containsExactly("Docker", "Kubernetes");
		assertThat(m.reason()).isEqualTo("Uses Java, Spring Boot · Fresher-friendly · In Hyderabad · Fits your goal: Java Developer");
		assertThat(m.score()).isBetween(0.7, 1.0);
	}

	@Test
	void freshersNeverSeeSeniorJobsAndUnrelatedJobsAreDropped() {
		assertThat(MatchScorer.score(FRESHER, new Candidate(2, "Senior Java Engineer", "Pune", false, List.of("Java"), false, null, null))).isEmpty();
		assertThat(MatchScorer.score(FRESHER, new Candidate(3, "Java Developer", "Pune", false, List.of("Java"), false, 4, null))).isEmpty();
		assertThat(MatchScorer.score(FRESHER, new Candidate(4, "Graphic Designer", "Pune", false, List.of("Figma"), true, 0, null))).isEmpty();
		ProfileData experienced = new ProfileData("A", null, "EXPERIENCED", List.of("Java"), List.of(), List.of(), List.of(), List.of(), List.of());
		assertThat(MatchScorer.score(experienced, new Candidate(5, "Senior Java Engineer", "Pune", false, List.of("Java"), false, 5, null))).isPresent();
	}

	@Test
	void genericSkillsAloneDoNotMakeAMatchAndSingleSkillJobsAreCapped() {
		ProfileData withDsa = new ProfileData("R", null, "FRESHER", List.of("Java", "Data Structures & Algorithms", "Git"),
				List.of(), List.of("Bengaluru"), List.of(), List.of(), List.of());
		assertThat(MatchScorer.score(withDsa, new Candidate(7, "Finance Content Creator", "Bengaluru", false,
				List.of("Data Structures & Algorithms", "Git"), true, null, null))).isEmpty();
		Match single = MatchScorer.score(withDsa, new Candidate(8, "Intern", "Bengaluru", false, List.of("Java"), true, null, null)).orElseThrow();
		Match rich = MatchScorer.score(withDsa, new Candidate(9, "Intern", "Bengaluru", false,
				List.of("Java", "Data Structures & Algorithms", "Git"), true, null, null)).orElseThrow();
		assertThat(rich.score()).isGreaterThan(single.score());
	}

	@Test
	void semanticSimilarityRaisesScoreWhenAvailable() {
		Candidate base = new Candidate(6, "Backend Developer", "Remote", true, List.of("Java", "Kafka"), true, null, null);
		double withoutVector = MatchScorer.score(FRESHER, base).map(Match::score).orElseThrow();
		Optional<Match> close = MatchScorer.score(FRESHER, new Candidate(6, base.title(), base.location(), true, base.skills(), true, null, 0.9));
		Optional<Match> far = MatchScorer.score(FRESHER, new Candidate(6, base.title(), base.location(), true, base.skills(), true, null, 0.5));
		assertThat(close.orElseThrow().score()).isGreaterThan(far.orElseThrow().score());
		assertThat(withoutVector).isPositive();
	}

	private static RawJob raw(String location, boolean remote, String region) {
		return new RawJob("1", "Dev", "Co", location, remote, region, "https://x.test", "", null, null);
	}

}
