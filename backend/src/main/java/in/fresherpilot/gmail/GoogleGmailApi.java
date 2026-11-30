package in.fresherpilot.gmail;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import in.fresherpilot.common.HtmlText;
import tools.jackson.databind.JsonNode;

/** Google implementation of {@link GmailApi} over plain REST (no Google SDK, keeps the jar small). */
class GoogleGmailApi implements GmailApi {

	private final RestClient http;

	private final GmailProperties props;

	private final String clientId;

	private final String clientSecret;

	GoogleGmailApi(RestClient http, GmailProperties props, String clientId, String clientSecret) {
		this.http = http;
		this.props = props;
		this.clientId = clientId;
		this.clientSecret = clientSecret;
	}

	@Override
	public Tokens exchangeCode(String code, String codeVerifier, String redirectUri) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "authorization_code");
		form.add("code", code);
		form.add("code_verifier", codeVerifier);
		form.add("redirect_uri", redirectUri);
		form.add("client_id", clientId);
		form.add("client_secret", clientSecret);
		JsonNode res = http.post().uri(props.tokenUri()).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
			.retrieve().body(JsonNode.class);
		return new Tokens(res.path("access_token").asString(), res.path("refresh_token").asString(null),
				res.path("scope").asString(""));
	}

	@Override
	public String refreshAccessToken(String refreshToken) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "refresh_token");
		form.add("refresh_token", refreshToken);
		form.add("client_id", clientId);
		form.add("client_secret", clientSecret);
		try {
			return http.post().uri(props.tokenUri()).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
				.retrieve().body(JsonNode.class).path("access_token").asString();
		}
		catch (HttpClientErrorException e) {
			if (e.getResponseBodyAsString().contains("invalid_grant")) {
				throw new RevokedException("Gmail access was revoked");
			}
			throw e;
		}
	}

	@Override
	public String profileEmail(String accessToken) {
		return http.get().uri(props.apiBase() + "/users/me/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
			.retrieve().body(JsonNode.class).path("emailAddress").asString();
	}

	@Override
	public List<MessageRef> listMessages(String accessToken, String query, int max) {
		JsonNode res = http.get()
			.uri(props.apiBase() + "/users/me/messages?q={q}&maxResults={max}", query, max)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
			.retrieve().body(JsonNode.class);
		List<MessageRef> out = new ArrayList<>();
		for (JsonNode m : res.path("messages")) {
			out.add(new MessageRef(m.path("id").asString(), m.path("threadId").asString()));
		}
		return out;
	}

	@Override
	public Message getMessage(String accessToken, String id) {
		JsonNode m = http.get().uri(props.apiBase() + "/users/me/messages/{id}?format=full", id)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
			.retrieve().body(JsonNode.class);
		return parse(m);
	}

	static Message parse(JsonNode m) {
		JsonNode payload = m.path("payload");
		Map<String, String> headers = new LinkedHashMap<>();
		for (JsonNode h : payload.path("headers")) {
			String name = h.path("name").asString("").toLowerCase(Locale.ROOT);
			String value = h.path("value").asString("");
			headers.merge(name, value, (a, b) -> a + "\n" + b);
		}
		String plain = findPart(payload, "text/plain");
		String body = plain != null ? plain : htmlToText(findPart(payload, "text/html"));
		long internal = m.path("internalDate").asLong(0);
		return new Message(m.path("id").asString(), m.path("threadId").asString(), headers, body == null ? "" : body,
				internal > 0 ? Instant.ofEpochMilli(internal) : null);
	}

	private static String findPart(JsonNode part, String mime) {
		if (mime.equalsIgnoreCase(part.path("mimeType").asString("")) && part.path("body").hasNonNull("data")) {
			return new String(Base64.getUrlDecoder().decode(part.path("body").path("data").asString()), StandardCharsets.UTF_8);
		}
		for (JsonNode child : part.path("parts")) {
			String found = findPart(child, mime);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private static String htmlToText(String html) {
		return html == null ? null : HtmlText.toPlain(html);
	}

	@Override
	public String send(String accessToken, String rawBase64Url, String threadId) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("raw", rawBase64Url);
		if (threadId != null) {
			body.put("threadId", threadId);
		}
		return http.post().uri(props.apiBase() + "/users/me/messages/send")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
			.contentType(MediaType.APPLICATION_JSON).body(body)
			.retrieve().body(JsonNode.class).path("id").asString();
	}

	@Override
	public void revoke(String token) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("token", token);
		http.post().uri(props.revokeUri()).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().toBodilessEntity();
	}

}
