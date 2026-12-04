package in.fresherpilot.interview;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import in.fresherpilot.interview.AnswerChecker.Checked;
import in.fresherpilot.interview.InterviewBank.Entry;
import in.fresherpilot.interview.InterviewBank.Point;
import in.fresherpilot.interview.InterviewPlanner.Kind;
import in.fresherpilot.interview.InterviewPlanner.Planned;
import in.fresherpilot.profile.ProfileData;
import in.fresherpilot.profile.SkillCatalog;
import tools.jackson.databind.json.JsonMapper;

class InterviewRulesTest {

	final InterviewBank bank = new InterviewBank(JsonMapper.builder().build());

	InterviewRulesTest() throws Exception {
	}

	private static ProfileData profile(List<String> skills, ProfileData.Project... projects) {
		return new ProfileData("Asha Rao", null, "FRESHER", skills, List.of("Java Developer"), List.of(), List.of(projects),
				List.of(new ProfileData.Education("B.Tech", "CSE", "JNTU", 2021, 2025, "8.1")), List.of());
	}

	private static ProfileData.Project project(String name, String... tech) {
		return new ProfileData.Project(name, "d", List.of(tech), null);
	}

	/** Quality gate for content edits: the sample must earn every point, and echoing the question must earn none. */
	@Test
	void everySampleAnswerCoversItsPointsAndTheQuestionAloneCoversNone() {
		List<String> problems = new java.util.ArrayList<>();
		for (Entry e : Stream.concat(bank.technical().stream(), bank.hr().stream()).toList()) {
			AnswerChecker.check(e.points(), e.answer()).stream().filter(c -> !c.hit()).forEach(c -> problems.add(e.id() + ": sample misses '" + c.label() + "'"));
			AnswerChecker.check(e.points(), e.question()).stream().filter(Checked::hit).forEach(c -> problems.add(e.id() + ": question gives away '" + c.label() + "'"));
			assertThat(e.points().size()).as(e.id()).isBetween(2, 5);
			assertThat(e.answer().length()).isLessThan(2000);
		}
		assertThat(problems).isEmpty();
		Set<String> ids = bank.technical().stream().map(Entry::id).collect(Collectors.toSet());
		assertThat(ids).hasSize(bank.technical().size());
		// Topics must be the canonical names used in profiles, or they would never be picked.
		assertThat(bank.technical()).allSatisfy(e -> assertThat(SkillCatalog.canonical(e.skill().toLowerCase())).isEqualTo(e.skill()));
	}

	@Test
	void matchesWordStartsButShortWordsWhole() {
		List<Point> p = List.of(new Point("big o", List.of("O(n)")), new Point("digit", List.of("#")), new Point("c++", List.of("C++")), new Point("collision", List.of("collision")));
		assertThat(AnswerChecker.check(p, "Big O notation, hash COLLISIONS")).extracting(Checked::hit).containsExactly(false, false, false, true);
		assertThat(AnswerChecker.check(p, "It is O(n) for 5 items in C++.")).extracting(Checked::hit).containsExactly(true, true, true, false);
	}

	@Test
	void plansSevenQuestionsFromTheUsersOwnProjectsAndSkills() {
		for (int seed = 0; seed < 40; seed++) {
			List<Planned> plan = InterviewPlanner.plan(profile(List.of("Java", "MySQL", "React"), project("Smart Library", "Java"), project("Chat", "React")), List.of(), Set.of(), bank,
					new Random(seed));
			assertThat(plan).extracting(Planned::kind).containsExactly(Kind.INTRO, Kind.PROJECT, Kind.PROJECT, Kind.TECHNICAL, Kind.TECHNICAL, Kind.TECHNICAL, Kind.HR);
			assertThat(plan.subList(3, 6)).extracting(Planned::topic).containsExactlyInAnyOrder("Java", "SQL", "React");
			assertThat(plan.get(1).question() + plan.get(2).question()).contains("Smart Library").contains("Chat");
			assertThat(plan.getFirst().sample()).contains("Asha Rao").contains("JNTU");
			assertThat(AnswerChecker.check(plan.getFirst().points(), plan.getFirst().sample())).allMatch(Checked::hit);
		}
	}

	@Test
	void asksTheJobsSkillsFirstAvoidsRepeatsAndWorksWithAnEmptyProfile() {
		List<Planned> forJob = InterviewPlanner.plan(profile(List.of("Java", "SQL", "Git")), List.of("Docker", "Python", "React"), Set.of(), bank, new Random(1));
		assertThat(forJob.subList(3, 6)).extracting(Planned::topic).containsExactlyInAnyOrder("Docker", "Python", "React");

		Set<String> asked = new HashSet<>(Set.of("java-hashmap", "java-string-immutable", "java-exceptions"));
		for (int seed = 0; seed < 20; seed++) {
			assertThat(InterviewPlanner.plan(profile(List.of("Java")), List.of("Java"), asked, bank, new Random(seed))).extracting(Planned::id).contains("java-collections")
				.doesNotContainAnyElementsOf(asked);
		}
		ProfileData empty = new ProfileData(null, null, null, null, null, null, null, null, null);
		assertThat(InterviewPlanner.plan(empty, List.of(), Set.of(), bank, new Random(2))).hasSize(7);
	}

}
