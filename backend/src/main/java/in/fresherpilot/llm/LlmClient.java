package in.fresherpilot.llm;

/**
 * One interface for every LLM provider (Gemini default, Groq fallback). Callers always get JSON text back and
 * must validate it: model output is untrusted.
 */
public interface LlmClient {

	/** Short provider id, e.g. "gemini". */
	String name();

	/** @throws LlmException on any provider failure (quota, timeout, bad response) */
	LlmResult completeJson(LlmRequest request);

	/**
	 * @param system fixed instructions written by us
	 * @param userData untrusted data (resume/email/job text). Providers send it as the user turn, never as
	 * instructions.
	 * @param maxOutputTokens hard cap on the response size
	 */
	record LlmRequest(String system, String userData, int maxOutputTokens) {
	}

	record LlmResult(String json, int totalTokens, String provider) {
	}

}
