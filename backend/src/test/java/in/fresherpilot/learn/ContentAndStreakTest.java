package in.fresherpilot.learn;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import in.fresherpilot.learn.ContentCatalog.Roadmap;
import in.fresherpilot.learn.ContentCatalog.Step;
import in.fresherpilot.profile.SkillCatalog;
import tools.jackson.databind.json.JsonMapper;

/** Guards the hand-written /content JSON: a broken roadmap should fail CI, not crash the app. */
class ContentAndStreakTest {

	private final ContentCatalog content = load();

	private static ContentCatalog load() {
		try {
			return new ContentCatalog(JsonMapper.builder().build());
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void allRoadmapsAreWellFormed() {
		List<Roadmap> all = content.roadmaps();
		assertThat(all).hasSizeGreaterThanOrEqualTo(10);
		assertThat(all).extracting(Roadmap::id).doesNotHaveDuplicates()
			.contains("dsa", "java-spring-boot", "system-design", "sql", "git", "cloud-basics", "llms", "rag", "vector-dbs", "agentic-ai");
		for (Roadmap rm : all) {
			assertThat(rm.id()).matches("[a-z0-9-]+");
			assertThat(rm.title()).isNotBlank();
			assertThat(rm.estHours()).isPositive();
			assertThat(rm.steps()).as(rm.id()).isNotEmpty();
			assertThat(rm.steps()).extracting(Step::id).as(rm.id()).doesNotHaveDuplicates();
			for (Step s : rm.steps()) {
				assertThat(s.id()).matches("[a-z0-9-]+");
				assertThat(s.resources()).as(rm.id() + "/" + s.id()).isNotEmpty()
					.allSatisfy(r -> {
						assertThat(r.url()).startsWith("https://");
						assertThat(r.type()).isIn("docs", "video", "course", "practice", "article", "repo");
					});
			}
			// Skills must be canonical names, or the skill-gap engine can't link gaps to roadmaps.
			assertThat(rm.skills()).as(rm.id()).allSatisfy(skill -> assertThat(SkillCatalog.canonical(skill)).isEqualTo(skill));
		}
	}

	@Test
	void skillResourceKeysAreCanonicalAndEveryGapGetsALink() {
		assertThat(content.skillResources().keySet()).allSatisfy(k -> assertThat(SkillCatalog.canonical(k).toLowerCase()).isEqualTo(k));
		assertThat(content.learnFor("Docker").roadmapId()).isEqualTo("cloud-basics");
		assertThat(content.learnFor("spring boot").roadmapId()).isEqualTo("java-spring-boot");
		assertThat(content.learnFor("Kafka").resources()).isNotEmpty();
		var unknown = content.learnFor("Apache Camel");
		assertThat(unknown.roadmapId()).isNull();
		assertThat(unknown.resources()).singleElement().satisfies(r -> assertThat(r.url())
			.isEqualTo("https://www.youtube.com/results?search_query=Apache+Camel+tutorial+for+beginners"));
	}

	@Test
	void streaks() {
		LocalDate today = LocalDate.of(2026, 11, 30);
		Set<LocalDate> days = new HashSet<>(List.of(today, today.minusDays(1), today.minusDays(2), today.minusDays(10),
				today.minusDays(11), today.minusDays(12), today.minusDays(13)));
		Streaks.Streak s = Streaks.compute(days, today);
		assertThat(s.current()).isEqualTo(3);
		assertThat(s.longest()).isEqualTo(4);
		assertThat(s.activeToday()).isTrue();

		// Yesterday still keeps the streak alive; two days ago breaks it.
		assertThat(Streaks.compute(List.of(today.minusDays(1), today.minusDays(2)), today).current()).isEqualTo(2);
		assertThat(Streaks.compute(List.of(today.minusDays(2)), today).current()).isZero();
		assertThat(Streaks.compute(List.of(), today)).isEqualTo(new Streaks.Streak(0, 0, false));
	}

}
