package in.fresherpilot.gmail;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Builds a plain-text RFC 5322 reply. Header values are stripped of CR/LF so user text can't inject headers. */
final class MimeMessages {

	private MimeMessages() {
	}

	record Reply(String from, String to, String subject, String body, String inReplyTo) {
	}

	static String build(Reply r) {
		StringBuilder sb = new StringBuilder();
		header(sb, "From", r.from());
		header(sb, "To", r.to());
		header(sb, "Subject", encodeWord(r.subject()));
		if (r.inReplyTo() != null && !r.inReplyTo().isBlank()) {
			header(sb, "In-Reply-To", r.inReplyTo());
			header(sb, "References", r.inReplyTo());
		}
		header(sb, "MIME-Version", "1.0");
		header(sb, "Content-Type", "text/plain; charset=UTF-8");
		header(sb, "Content-Transfer-Encoding", "base64");
		sb.append("\r\n");
		String body = r.body().replace("\r\n", "\n").replace("\n", "\r\n");
		sb.append(Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(body.getBytes(StandardCharsets.UTF_8)));
		return sb.toString();
	}

	/** base64url of the whole message, as the Gmail API's "raw" field wants. */
	static String raw(Reply r) {
		return Base64.getUrlEncoder().encodeToString(build(r).getBytes(StandardCharsets.UTF_8));
	}

	private static void header(StringBuilder sb, String name, String value) {
		sb.append(name).append(": ").append(value == null ? "" : value.replaceAll("[\\r\\n]+", " ").strip()).append("\r\n");
	}

	/** RFC 2047 for non-ASCII subjects (Hindi/Telugu names etc.). */
	static String encodeWord(String s) {
		if (s == null) {
			return "";
		}
		String flat = s.replaceAll("[\\r\\n]+", " ").strip();
		boolean ascii = flat.chars().allMatch(c -> c >= 32 && c < 127);
		return ascii ? flat : "=?UTF-8?B?" + Base64.getEncoder().encodeToString(flat.getBytes(StandardCharsets.UTF_8)) + "?=";
	}

}
