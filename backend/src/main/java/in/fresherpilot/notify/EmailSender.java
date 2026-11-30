package in.fresherpilot.notify;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/** Transactional email (daily digest). Brevo free: 300/day; Resend free: 100/day. Off when not configured. */
public interface EmailSender {

	boolean available();

	void send(String to, String subject, String html, String text, String unsubscribeUrl);

	/** One-click unsubscribe headers (RFC 8058) so Gmail shows its own "Unsubscribe" button. */
	static Map<String, String> unsubscribeHeaders(String url) {
		return Map.of("List-Unsubscribe", "<" + url + ">", "List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
	}

	class Disabled implements EmailSender {

		@Override
		public boolean available() {
			return false;
		}

		@Override
		public void send(String to, String subject, String html, String text, String unsubscribeUrl) {
			throw new IllegalStateException("Email is not configured");
		}

	}

	class Brevo implements EmailSender {

		private final RestClient http;

		private final String from;

		Brevo(RestClient.Builder builder, String apiKey, String from) {
			this.http = builder.baseUrl("https://api.brevo.com/v3").defaultHeader("api-key", apiKey).build();
			this.from = from;
		}

		@Override
		public boolean available() {
			return true;
		}

		@Override
		public void send(String to, String subject, String html, String text, String unsubscribeUrl) {
			http.post().uri("/smtp/email").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("sender", Map.of("name", "FresherPilot", "email", from), "to", List.of(Map.of("email", to)),
						"subject", subject, "htmlContent", html, "textContent", text, "headers", unsubscribeHeaders(unsubscribeUrl)))
				.retrieve().toBodilessEntity();
		}

	}

	class Resend implements EmailSender {

		private final RestClient http;

		private final String from;

		Resend(RestClient.Builder builder, String apiKey, String from) {
			this.http = builder.baseUrl("https://api.resend.com").defaultHeader("Authorization", "Bearer " + apiKey).build();
			this.from = from;
		}

		@Override
		public boolean available() {
			return true;
		}

		@Override
		public void send(String to, String subject, String html, String text, String unsubscribeUrl) {
			http.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("from", "FresherPilot <" + from + ">", "to", List.of(to), "subject", subject, "html", html,
						"text", text, "headers", unsubscribeHeaders(unsubscribeUrl)))
				.retrieve().toBodilessEntity();
		}

	}

}
