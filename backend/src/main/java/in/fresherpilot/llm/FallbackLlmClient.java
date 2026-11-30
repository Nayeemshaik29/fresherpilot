package in.fresherpilot.llm;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Tries each configured provider in order (Gemini → Groq). Throws only when all of them fail or none is set. */
public class FallbackLlmClient implements LlmClient {

	private static final Logger log = LoggerFactory.getLogger(FallbackLlmClient.class);

	private final List<LlmClient> providers;

	public FallbackLlmClient(List<LlmClient> providers) {
		this.providers = List.copyOf(providers);
	}

	public boolean available() {
		return !providers.isEmpty();
	}

	@Override
	public String name() {
		return "fallback";
	}

	@Override
	public LlmResult completeJson(LlmRequest request) {
		if (providers.isEmpty()) {
			throw new LlmException("No LLM provider configured (set GEMINI_API_KEY or GROQ_API_KEY)");
		}
		LlmException last = null;
		for (LlmClient p : providers) {
			try {
				return p.completeJson(request);
			}
			catch (LlmException e) {
				log.warn("LLM provider {} failed, trying next: {}", p.name(), e.getMessage());
				last = e;
			}
		}
		throw last;
	}

}
