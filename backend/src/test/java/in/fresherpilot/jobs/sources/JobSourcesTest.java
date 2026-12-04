package in.fresherpilot.jobs.sources;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import in.fresherpilot.jobs.JobsProperties;
import in.fresherpilot.jobs.RawJob;

class JobSourcesTest {

	@Test
	void greenhouseReadsEachBoardAndSkipsFailingOnes() {
		RestClient.Builder b = RestClient.builder().baseUrl("https://gh.test/v1");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo("https://gh.test/v1/boards/groww/jobs?content=true")).andRespond(withSuccess("""
				{"jobs":[{"id":123,"title":"SDE 1","company_name":"Groww","location":{"name":"Bengaluru, India"},
				  "absolute_url":"https://job-boards.greenhouse.io/groww/jobs/123","content":"&lt;p&gt;Java&lt;/p&gt;",
				  "first_published":"2026-11-20T10:00:00-05:00"}]}""", MediaType.APPLICATION_JSON));
		server.expect(requestTo("https://gh.test/v1/boards/broken/jobs?content=true")).andRespond(withServerError());
		var src = new JobSources.GreenhouseSource(b.build(), new JobsProperties.Greenhouse(true, List.of("groww", "broken")));
		List<RawJob> jobs = src.fetch();
		assertThat(jobs).singleElement().satisfies(j -> {
			assertThat(j.externalId()).isEqualTo("groww:123");
			assertThat(j.company()).isEqualTo("Groww");
			assertThat(j.location()).isEqualTo("Bengaluru, India");
			assertThat(j.applyUrl()).startsWith("https://job-boards.greenhouse.io/");
			assertThat(j.postedAt()).isNotNull();
		});
	}

	@Test
	void leverMarksRemoteAndIndiaCountry() {
		RestClient.Builder b = RestClient.builder().baseUrl("https://lever.test/v0");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo("https://lever.test/v0/postings/meesho?mode=json")).andRespond(withSuccess("""
				[{"id":"abc","text":"Associate Software Engineer","country":"IN","workplaceType":"remote",
				  "categories":{"location":"Bangalore"},"hostedUrl":"https://jobs.lever.co/meesho/abc",
				  "description":"<p>Kotlin</p>","additional":"<p>Freshers</p>","createdAt":1763600000000}]""", MediaType.APPLICATION_JSON));
		List<RawJob> jobs = new JobSources.LeverSource(b.build(), new JobsProperties.Lever(true, List.of("meesho"))).fetch();
		assertThat(jobs).singleElement().satisfies(j -> {
			assertThat(j.externalId()).isEqualTo("meesho:abc");
			assertThat(j.company()).isEqualTo("Meesho");
			assertThat(j.remote()).isTrue();
			assertThat(j.location()).contains("India").contains("Bangalore");
			assertThat(j.descriptionHtml()).contains("Kotlin").contains("Freshers");
		});
	}

	@Test
	void ashbyUsesSecondaryLocationsAndSkipsUnlistedAndForeignJobs() {
		RestClient.Builder b = RestClient.builder().baseUrl("https://ashby.test");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo("https://ashby.test/job-board/sarvam")).andRespond(withSuccess("""
				{"jobs":[
				 {"id":"1","title":"ML Engineer","location":"Singapore","isRemote":false,"jobUrl":"https://jobs.ashbyhq.com/sarvam/1","descriptionHtml":"<p>Python</p>",
				  "publishedAt":"2026-11-20T10:00:00.000+00:00","secondaryLocations":[{"location":"HQ","address":{"postalAddress":{"addressCountry":"India"}}}]},
				 {"id":"2","title":"Hidden","location":"Delhi","isListed":false,"jobUrl":"https://jobs.ashbyhq.com/sarvam/2"},
				 {"id":"3","title":"US role","location":"New York","jobUrl":"https://jobs.ashbyhq.com/sarvam/3"}]}""", MediaType.APPLICATION_JSON));
		assertThat(new JobSources.AshbySource(b.build(), true, List.of("sarvam")).fetch()).singleElement().satisfies(j -> {
			assertThat(j.externalId()).isEqualTo("sarvam:1");
			assertThat(j.location()).isEqualTo("Singapore / HQ, India");
		});
	}

	@Test
	void smartRecruitersFetchesDetailsOnlyForJuniorToMidTechRoles() {
		RestClient.Builder b = RestClient.builder().baseUrl("https://sr.test");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo("https://sr.test/companies/Swiggy/postings?country=in&limit=100&offset=0")).andRespond(withSuccess("""
				{"content":[{"id":"1","name":"Sales Manager","location":{}},{"id":"2","name":"Senior Software Engineer","location":{}},
				 {"id":"3","name":"Software Engineer 1","releasedDate":"2026-12-03T11:06:08.440Z","location":{"fullLocation":"Bangalore, , India"}}]}""",
				MediaType.APPLICATION_JSON));
		server.expect(requestTo("https://sr.test/companies/Swiggy/postings/3")).andRespond(withSuccess("""
				{"postingUrl":"https://jobs.smartrecruiters.com/Swiggy/3","jobAd":{"sections":{"jobDescription":{"text":"<p>Java</p>"},"qualifications":{"text":"Freshers"}}}}""",
				MediaType.APPLICATION_JSON));
		assertThat(new JobSources.SmartRecruitersSource(b.build(), true, List.of("Swiggy"), java.time.Duration.ZERO).fetch()).singleElement().satisfies(j -> {
			assertThat(j.applyUrl()).isEqualTo("https://jobs.smartrecruiters.com/Swiggy/3");
			assertThat(j.location()).isEqualTo("Bangalore, India");
			assertThat(j.descriptionHtml()).contains("Java").contains("Freshers");
		});
		server.verify();
	}

	@Test
	void adzunaAndJoobleAreOffWithoutKeysAndParseWithKeys() {
		assertThat(new JobSources.AdzunaSource(RestClient.create(), new JobsProperties.Adzuna("", "", List.of())).enabled()).isFalse();
		assertThat(new JobSources.JoobleSource(RestClient.create(), new JobsProperties.Jooble(null, List.of())).enabled()).isFalse();

		RestClient.Builder b = RestClient.builder().baseUrl("https://adz.test/in");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://adz.test/in/search/1?app_id=id&app_key=key&what=fresher")))
			.andRespond(withSuccess("""
					{"results":[{"id":"9","title":"Graduate Trainee","company":{"display_name":"TCS"},
					  "location":{"display_name":"Chennai, Tamil Nadu"},"redirect_url":"https://adzuna.in/land/9",
					  "description":"Freshers","salary_min":300000,"salary_max":400000,"created":"2026-11-25T08:00:00Z"}]}""",
					MediaType.APPLICATION_JSON));
		List<RawJob> adz = new JobSources.AdzunaSource(b.build(), new JobsProperties.Adzuna("id", "key", List.of("fresher developer"))).fetch();
		assertThat(adz).singleElement().satisfies(j -> {
			assertThat(j.location()).isEqualTo("Chennai, Tamil Nadu, India");
			assertThat(j.salary()).isEqualTo("₹300000–₹400000 / year");
		});

		RestClient.Builder jb = RestClient.builder().baseUrl("https://jooble.test/api");
		MockRestServiceServer js = MockRestServiceServer.bindTo(jb).build();
		js.expect(requestTo("https://jooble.test/api/k")).andExpect(method(HttpMethod.POST))
			.andExpect(jsonPath("$.location").value("India"))
			.andRespond(withSuccess("""
					{"jobs":[{"id":77,"title":"Junior Developer","company":"Infy","location":"Pune","type":"Full-time",
					  "link":"https://jooble.org/desc/77","snippet":"Java","salary":"","updated":"2026-11-25T08:00:00.000"}]}""",
					MediaType.APPLICATION_JSON));
		List<RawJob> joo = new JobSources.JoobleSource(jb.build(), new JobsProperties.Jooble("k", List.of("junior developer"))).fetch();
		assertThat(joo).singleElement().satisfies(j -> {
			assertThat(j.externalId()).isEqualTo("77");
			assertThat(j.location()).isEqualTo("Pune, India");
			assertThat(j.salary()).isNull();
			assertThat(j.postedAt()).isNotNull();
		});
	}

	@Test
	void remotiveKeepsRegionForIndiaCheck() {
		RestClient.Builder b = RestClient.builder().baseUrl("https://rem.test/api");
		MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
		server.expect(requestTo("https://rem.test/api/remote-jobs?category=software-dev&limit=200")).andRespond(withSuccess("""
				{"jobs":[{"id":1,"title":"Dev","company_name":"X ","candidate_required_location":"Worldwide",
				  "url":"https://remotive.com/remote-jobs/1","description":"<p>Go</p>","salary":"","publication_date":"2026-11-25T11:26:35"}]}""",
				MediaType.APPLICATION_JSON));
		List<RawJob> jobs = new JobSources.RemotiveSource(b.build(), true).fetch();
		assertThat(jobs).singleElement().satisfies(j -> {
			assertThat(j.remote()).isTrue();
			assertThat(j.remoteRegion()).isEqualTo("Worldwide");
			assertThat(j.company()).isEqualTo("X");
		});
	}

}
