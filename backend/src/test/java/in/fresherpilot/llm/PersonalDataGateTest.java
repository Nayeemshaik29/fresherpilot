package in.fresherpilot.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import in.fresherpilot.TestcontainersConfiguration;
import in.fresherpilot.gmail.EmailClassifier;

/** Default config: an LLM is configured, but personal content (emails, resumes) must never be sent to it. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PersonalDataGateTest {

	@MockitoBean
	FallbackLlmClient llm;

	@Autowired
	LlmGateway gateway;

	@Autowired
	EmailClassifier classifier;

	@Test
	void emailsStayOnOurServerByDefault() {
		when(llm.available()).thenReturn(true);
		assertThat(gateway.available()).isTrue();
		assertThat(gateway.availableForPersonalData()).isFalse();
		var out = classifier.classify(UUID.randomUUID(),
				List.of(new EmailClassifier.Input("m1", "hr@acme.com", "Interview", "We'd like to schedule an interview")));
		assertThat(out.get("m1").classifiedBy()).isEqualTo("basic");
		verify(llm, never()).completeJson(any());
	}

}
