package in.fresherpilot.gmail;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** The few Google OAuth + Gmail REST calls we need. One interface so tests never touch Google. */
public interface GmailApi {

	String SCOPE_READ = "https://www.googleapis.com/auth/gmail.readonly";

	String SCOPE_COMPOSE = "https://www.googleapis.com/auth/gmail.compose";

	record Tokens(String accessToken, String refreshToken, String scope) {
	}

	record MessageRef(String id, String threadId) {
	}

	/** @param headers lower-case header name → value (repeated headers joined with "\n") */
	record Message(String id, String threadId, Map<String, String> headers, String bodyText, Instant receivedAt) {
	}

	/** Thrown when Google says the refresh token is no longer valid (user revoked access). */
	class RevokedException extends RuntimeException {

		public RevokedException(String message) {
			super(message);
		}

	}

	Tokens exchangeCode(String code, String codeVerifier, String redirectUri);

	String refreshAccessToken(String refreshToken);

	String profileEmail(String accessToken);

	List<MessageRef> listMessages(String accessToken, String query, int max);

	Message getMessage(String accessToken, String id);

	/** @param rawBase64Url RFC 2822 message, base64url encoded */
	String send(String accessToken, String rawBase64Url, String threadId);

	void revoke(String token);

}
