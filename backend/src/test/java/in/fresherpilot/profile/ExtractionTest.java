package in.fresherpilot.profile;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import in.fresherpilot.profile.ProfileData.Project;

class ExtractionTest {

	@Test
	void skillCatalogFindsCanonicalSkillsWithoutFalsePositives() {
		List<String> skills = SkillCatalog.findIn(
				"Core Java, springboot, Node.js, C++, ReactJS, postgres. I will go to the gym in spring and rest.");
		assertThat(skills).contains("Java", "Spring Boot", "Node.js", "C++", "React", "PostgreSQL")
			.doesNotContain("Go", "REST APIs", "Spring Framework", "JavaScript", "C");
	}

	@Test
	void canonicalKeepsUnknownSkills() {
		assertThat(SkillCatalog.canonical("  spring-boot ")).isEqualTo("Spring Boot");
		assertThat(SkillCatalog.canonical("Apache Camel")).isEqualTo("Apache Camel");
	}

	@Test
	void heuristicParserReadsNameDegreeCitiesAndSkills() {
		ProfileData p = new HeuristicResumeParser().parse(TestPdfs.SAMPLE_RESUME);
		assertThat(p.fullName()).isEqualTo("Ravi Kumar");
		assertThat(p.skills()).contains("Java", "Spring Boot", "MySQL", "REST APIs", "Docker", "React",
				"Data Structures & Algorithms");
		assertThat(p.preferredCities()).contains("Hyderabad", "Bengaluru", "Pune", "Remote");
		assertThat(p.education()).first().satisfies(e -> {
			assertThat(e.degree()).isEqualTo("B.Tech");
			assertThat(e.startYear()).isEqualTo(2021);
			assertThat(e.endYear()).isEqualTo(2025);
		});
		assertThat(p.experienceLevel()).isEqualTo("INTERN");
	}

	@Test
	void normalizerDedupesTrimsCapsAndSanitisesUrls() {
		ProfileData messy = new ProfileData("  Ravi   Kumar ", "", "fresher",
				List.of("java", "Java ", " ", "springboot", "Spring Boot"), null, List.of("bangalore", "Bengaluru"),
				List.of(new Project("Shop", "x", List.of("react"), "javascript:alert(1)"),
						new Project("Blog", null, null, "github.com/ravi/blog"), new Project(" ", null, null, null)),
				null, null);
		ProfileData p = ProfileNormalizer.normalize(messy);
		assertThat(p.fullName()).isEqualTo("Ravi Kumar");
		assertThat(p.headline()).isNull();
		assertThat(p.experienceLevel()).isEqualTo("FRESHER");
		assertThat(p.skills()).containsExactly("Java", "Spring Boot");
		assertThat(p.preferredCities()).containsExactly("Bengaluru");
		assertThat(p.targetRoles()).isEmpty();
		assertThat(p.projects()).extracting(Project::url).containsExactly(null, "https://github.com/ravi/blog");
		assertThat(p.projects()).hasSize(2);
	}

}
