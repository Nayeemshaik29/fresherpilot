package in.fresherpilot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.TooManyRequestsException;
import in.fresherpilot.llm.FallbackLlmClient;
import in.fresherpilot.llm.LlmClient.LlmRequest;
import in.fresherpilot.llm.LlmClient.LlmResult;
import in.fresherpilot.llm.LlmGateway;
import in.fresherpilot.profile.TestPdfs;

/** Full stack against real Postgres+pgvector: sign in → upload resume → review → confirm. LLM provider is mocked. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = { "app.auth.dev-login=true", "app.llm.daily-requests-per-user=2", "app.llm.personal-data-allowed=true" })
class ProfileFlowIntegrationTest {

	@Autowired
	MockMvc mvc;

	@Autowired
	AuditService audit;

	@Autowired
	LlmGateway gateway;

	@MockitoBean
	FallbackLlmClient llm;

	String token;

	@BeforeEach
	void signIn() throws Exception {
		String email = "fresher-" + UUID.randomUUID() + "@example.com";
		String body = mvc.perform(post("/api/auth/dev-login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"name\":\"Ravi Kumar\",\"acceptPrivacy\":true}"))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		token = JsonPath.read(body, "$.token");
		when(llm.available()).thenReturn(true);
		when(llm.completeJson(any())).thenReturn(new LlmResult("""
				{"fullName":"Ravi Kumar","headline":"Java developer","experienceLevel":"FRESHER",
				 "skills":["Java","Spring Boot"],"targetRoles":["Java Developer"],"preferredCities":["Hyderabad"],
				 "projects":[{"name":"Library app","description":"CRUD","techStack":["Spring Boot"],"url":"https://github.com/r/lib"}],
				 "education":[{"degree":"B.Tech","field":"CSE","institution":"JNTU","startYear":2021,"endYear":2025,"score":"8.1"}],
				 "experience":[]}""", 500, "gemini"));
	}

	@Test
	void apiRequiresTokenAndPublicEndpointsAreOpen() throws Exception {
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me").header("Authorization", "Bearer not-a-jwt")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/health")).andExpect(status().isOk());
		mvc.perform(get("/api/auth/providers"))
			.andExpect(jsonPath("$.google").value(false))
			.andExpect(jsonPath("$.devLogin").value(true));
		mvc.perform(get("/api/health")).andExpect(header().string("X-Frame-Options", "DENY"));
	}

	@Test
	void signInUploadReviewConfirm() throws Exception {
		mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Ravi Kumar"))
			.andExpect(jsonPath("$.profileStatus").value("NONE"))
			.andExpect(jsonPath("$.aiConsent").value(false));

		MockMultipartFile pdf = new MockMultipartFile("file", "resume.pdf", "application/pdf",
				TestPdfs.withText(TestPdfs.SAMPLE_RESUME));

		// No consent → refused before anything is read.
		mvc.perform(multipart("/api/profile/resume").file(pdf).header("Authorization", "Bearer " + token))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("consent_required"));

		mvc.perform(multipart("/api/profile/resume").file(pdf).param("consent", "true")
			.header("Authorization", "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("DRAFT"))
			.andExpect(jsonPath("$.parsedBy").value("gemini"))
			.andExpect(jsonPath("$.profile.skills[0]").value("Java"))
			.andExpect(jsonPath("$.profile.projects[0].url").value("https://github.com/r/lib"))
			.andExpect(jsonPath("$.profile.education[0].endYear").value(2025));

		// Same resume again → served from cache, provider not called twice.
		mvc.perform(multipart("/api/profile/resume").file(pdf).header("Authorization", "Bearer " + token))
			.andExpect(status().isOk());
		verify(llm, times(1)).completeJson(any());

		// Invalid edit is rejected by validation.
		mvc.perform(put("/api/profile").header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"experienceLevel\":\"CEO\",\"projects\":[{\"name\":\"x\",\"url\":\"javascript:alert(1)\"}]}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("validation_failed"));

		mvc.perform(put("/api/profile").header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON).content("{not json"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("bad_request"));

		mvc.perform(put("/api/profile").header("Authorization", "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"fullName":"Ravi K","experienceLevel":"FRESHER","skills":["java","Docker","docker"],
					 "targetRoles":["Backend Developer"],"preferredCities":["bangalore"]}"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CONFIRMED"))
			.andExpect(jsonPath("$.profile.skills.length()").value(2))
			.andExpect(jsonPath("$.profile.preferredCities[0]").value("Bengaluru"));

		String me = mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
			.andExpect(jsonPath("$.profileStatus").value("CONFIRMED"))
			.andExpect(jsonPath("$.aiConsent").value(true))
			.andReturn().getResponse().getContentAsString();
		UUID userId = UUID.fromString(JsonPath.read(me, "$.id"));
		assertThat(audit.actionsFor(userId)).contains("LOGIN", "LLM_CALL", "RESUME_PARSED", "PROFILE_CONFIRMED");
	}

	@Test
	void rejectsNonPdfUploads() throws Exception {
		MockMultipartFile fake = new MockMultipartFile("file", "resume.pdf", "application/pdf", "hello".getBytes());
		mvc.perform(multipart("/api/profile/resume").file(fake).param("consent", "true")
			.header("Authorization", "Bearer " + token))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("not_pdf"));
		MockMultipartFile word = new MockMultipartFile("file", "resume.docx", "application/msword", new byte[] { 1 });
		mvc.perform(multipart("/api/profile/resume").file(word).param("consent", "true")
			.header("Authorization", "Bearer " + token))
			.andExpect(jsonPath("$.code").value("not_pdf"));
	}

	@Test
	void dailyLlmBudgetIsEnforcedPerUser() throws Exception {
		String me = mvc.perform(get("/api/me").header("Authorization", "Bearer " + token)).andReturn().getResponse()
			.getContentAsString();
		UUID userId = UUID.fromString(JsonPath.read(me, "$.id"));
		gateway.completeJson(userId, "t", new LlmRequest("s", "a-" + UUID.randomUUID(), 10));
		gateway.completeJson(userId, "t", new LlmRequest("s", "b-" + UUID.randomUUID(), 10));
		assertThatThrownBy(() -> gateway.completeJson(userId, "t", new LlmRequest("s", "c-" + UUID.randomUUID(), 10)))
			.isInstanceOf(TooManyRequestsException.class);
	}

}
