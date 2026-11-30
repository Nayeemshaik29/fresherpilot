package in.fresherpilot.llm;

import java.util.List;

/** Text → unit-length vectors for pgvector. When unavailable (no key), matching falls back to skills only. */
public interface EmbeddingClient {

	/** Must match the {@code vector(768)} columns. */
	int DIMENSIONS = 768;

	boolean available();

	/** @throws LlmException on provider failure (callers retry via the task queue) */
	List<float[]> embed(List<String> texts);

	/** pgvector text literal, e.g. {@code [0.1,0.2]}. */
	static String toPgVector(float[] v) {
		StringBuilder sb = new StringBuilder(v.length * 10).append('[');
		for (int i = 0; i < v.length; i++) {
			if (i > 0) {
				sb.append(',');
			}
			sb.append(v[i]);
		}
		return sb.append(']').toString();
	}

}
