package in.fresherpilot.companies;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import in.fresherpilot.companies.CompanyCatalog.Purpose;
import in.fresherpilot.companies.Referral.Who;
import in.fresherpilot.profile.ProfileData;
import tools.jackson.databind.json.JsonMapper;

class CompanyRulesTest {

	private static List<CompanyCatalog.Contact> find(String text, String domain) {
		return ContactExtractor.find(text, domain, "https://jobs.example/1");
	}

	/** Wording taken from real job posts. */
	@Test
	void labelsWhatEachMailboxIsFor() {
		assertThat(find("JumpCloud will never ask for any payment. If you are unsure of their authenticity, contact us at recruiting@jumpcloud.com with the subject line \"Scam Notice\".", "jumpcloud.com"))
			.singleElement().satisfies(c -> {
				assertThat(c.purpose()).isEqualTo(Purpose.VERIFY);
				assertThat(c.note()).startsWith("If you are unsure").contains("Scam Notice");
			});
		assertThat(find("If you need an accommodation to participate in the application process, please contact hr@rubrik.com. Thanks.", "rubrik.com"))
			.singleElement().satisfies(c -> assertThat(c.purpose()).isEqualTo(Purpose.ACCESSIBILITY));
		assertThat(find("Great work awaits.\nSend your resume to Careers@sarvam.ai today", "sarvam.ai"))
			.singleElement().satisfies(c -> {
				assertThat(c.email()).isEqualTo("careers@sarvam.ai");
				assertThat(c.purpose()).isEqualTo(Purpose.APPLY);
				assertThat(c.note()).isEqualTo("Send your resume to Careers@sarvam.ai today");
			});
	}

	@Test
	void ignoresNamedPeopleOtherTeamsAndOtherDomains() {
		assertThat(find("noopur.mer@rubrik.com privacy@rubrik.com chris@rubrik.com hr.rubrik@gmail.com hr@rubrik.com.evil.com hr@notrubrik.com shruti@rubrik.com", "rubrik.com")).isEmpty();
	}

	@Test
	void catalogIsConsistent() throws Exception {
		var all = new CompanyCatalog(JsonMapper.builder().build()).all();
		assertThat(all).hasSizeGreaterThan(50).allSatisfy(c -> {
			assertThat(c.careersUrl()).startsWith("https://");
			assertThat(c.domain()).doesNotContain("/");
			assertThat(c.source() == null).isEqualTo(c.board() == null);
			assertThat(c.contacts()).allSatisfy(x -> assertThat(x.email()).endsWith("@" + c.domain()));
		});
		assertThat(new HashSet<>(all.stream().map(CompanyCatalog.Company::id).toList())).hasSameSizeAs(all);
	}

	@Test
	void referralOpensLinkedInSearchesAndWritesShortNotes() {
		var edu = new ProfileData.Education("B.Tech", "CSE", "JNTU Hyderabad", 2021, 2025, "8.1");
		var profile = new ProfileData("Asha Rao", null, "FRESHER", List.of("Java", "SQL", "React", "Git"), List.of("Java Developer"), List.of(), List.of(), List.of(edu), List.of());
		Referral r = Referral.of("Meesho", profile);
		assertThat(r.searches()).extracting(Referral.Search::who).containsExactly(Who.ALUMNI, Who.TEAM, Who.RECRUITERS, Who.CAMPUS);
		assertThat(r.searches().getFirst().url()).isEqualTo("https://www.linkedin.com/search/results/people/?keywords=Meesho%20JNTU%20Hyderabad");
		assertThat(r.note()).contains("Asha").contains("JNTU Hyderabad").hasSizeLessThanOrEqualTo(200);
		assertThat(r.message()).contains("Java, SQL, React").doesNotContain("Git");

		assertThat(Referral.of("A very long company name ".repeat(3), profile).note()).hasSizeLessThanOrEqualTo(200);
		assertThat(Referral.of("Meesho", null).searches()).extracting(Referral.Search::who).doesNotContain(Who.ALUMNI);
	}

}
