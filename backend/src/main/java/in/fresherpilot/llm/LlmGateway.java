package in.fresherpilot.llm;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.TooManyRequestsException;
import in.fresherpilot.llm.LlmClient.LlmRequest;
import in.fresherpilot.llm.LlmClient.LlmResult;

/**
 * The only way feature code should call an LLM: cache first, then enforce the per-user daily budget, then call the
 * provider chain, then audit. Keeps us inside free tiers.
 */
@Service
public class LlmGateway {

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	private final FallbackLlmClient client;

	private final JdbcClient jdbc;

	private final LlmProperties props;

	private final AuditService audit;

	LlmGateway(FallbackLlmClient client, JdbcClient jdbc, LlmProperties props, AuditService audit) {
		this.client = client;
		this.jdbc = jdbc;
		this.props = props;
		this.audit = audit;
	}

	public boolean available() {
		return client.available();
	}

	/**
	 * May personal content (resume text, emails) be sent to the LLM? Only when the operator confirms the providers do
	 * not use API data to train or improve models (e.g. Gemini paid tier). Unpaid Gemini quota does, and Google's Gmail
	 * Limited Use policy forbids that for email content. Default: false → rules/templates instead.
	 */
	public boolean availableForPersonalData() {
		return client.available() && props.personalDataAllowed();
	}

	/**
	 * @param purpose short label, also part of the cache key (bump its version when the prompt changes)
	 * @throws TooManyRequestsException when the user's daily budget is used up
	 * @throws LlmException when every provider fails
	 */
	public LlmResult completeJson(UUID userId, String purpose, LlmRequest request) {
		String key = sha256(userId + "\n" + purpose + "\n" + request.system() + "\n" + request.userData());
		Optional<LlmResult> cached = jdbc.sql("SELECT response, provider FROM llm_cache WHERE cache_key = ?")
			.param(key)
			.query((rs, n) -> new LlmResult(rs.getString(1), 0, rs.getString(2)))
			.optional();
		if (cached.isPresent()) {
			return cached.get();
		}
		LocalDate today = LocalDate.now(IST);
		checkBudget(userId, today);
		LlmResult result = client.completeJson(request);
		jdbc.sql("""
				INSERT INTO llm_usage (user_id, day, requests, tokens) VALUES (?, ?, 1, ?)
				ON CONFLICT (user_id, day) DO UPDATE
				SET requests = llm_usage.requests + 1, tokens = llm_usage.tokens + EXCLUDED.tokens
				""").params(userId, today, result.totalTokens()).update();
		jdbc.sql("INSERT INTO llm_cache (cache_key, purpose, response, provider, user_id) VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING")
			.params(key, purpose, result.json(), result.provider(), userId)
			.update();
		audit.record(userId, "LLM_CALL", purpose + " via " + result.provider() + " tokens=" + result.totalTokens());
		return result;
	}

	private void checkBudget(UUID userId, LocalDate today) {
		boolean over = jdbc.sql("SELECT requests >= ? OR tokens >= ? FROM llm_usage WHERE user_id = ? AND day = ?")
			.params(props.dailyRequestsPerUser(), props.dailyTokensPerUser(), userId, today)
			.query(Boolean.class)
			.optional()
			.orElse(false);
		if (over) {
			throw new TooManyRequestsException("You've used today's free AI limit. Please try again tomorrow.");
		}
	}

	static String sha256(String s) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

}
