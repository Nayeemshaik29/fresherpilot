package in.fresherpilot.gmail;

import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import in.fresherpilot.auth.AuthProperties;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.queue.TaskQueue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
class InboxController {

	private static final Map<String, String> FILTERS = Map.of(
			"needs_reply", " AND needs_reply AND status = 'NEW' AND category <> 'SCAM'",
			"all", " AND category <> 'SPAM'",
			"scams", " AND (category = 'SCAM' OR scam_risk IN ('MEDIUM', 'HIGH'))");

	private final GmailConnectService connect;

	private final InboxService inbox;

	private final TaskQueue queue;

	private final JdbcClient jdbc;

	private final AuthProperties auth;

	InboxController(GmailConnectService connect, InboxService inbox, TaskQueue queue, JdbcClient jdbc, AuthProperties auth) {
		this.connect = connect;
		this.inbox = inbox;
		this.queue = queue;
		this.jdbc = jdbc;
		this.auth = auth;
	}

	// ---------------------------------------------------------------- Gmail connection

	@GetMapping("/api/gmail/status")
	GmailConnectService.Status status(@AuthenticationPrincipal Jwt jwt) {
		return connect.status(userId(jwt));
	}

	record ConnectUrl(String url) {
	}

	@PostMapping("/api/gmail/connect")
	ConnectUrl connectUrl(@AuthenticationPrincipal Jwt jwt) {
		return new ConnectUrl(connect.connectUrl(userId(jwt)));
	}

	/** Google redirects the browser here. Public, but only a valid one-time state from /connect is accepted. */
	@GetMapping("/api/gmail/oauth/callback")
	void callback(@RequestParam(required = false) String code, @RequestParam(required = false) String state,
			@RequestParam(required = false) String error, HttpServletResponse response) throws IOException {
		response.sendRedirect(auth.frontendUrl() + connect.callback(code, state, error));
	}

	@DeleteMapping("/api/gmail")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void disconnect(@AuthenticationPrincipal Jwt jwt) {
		connect.disconnect(userId(jwt));
	}

	@PostMapping("/api/inbox/sync")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void sync(@AuthenticationPrincipal Jwt jwt) {
		UUID id = userId(jwt);
		if (!connect.status(id).connected()) {
			throw new BadRequestException("gmail_not_connected", "Connect Gmail first.");
		}
		queue.enqueue(GmailTasks.SYNC, id.toString(), GmailTasks.syncKey(id), Duration.ZERO);
	}

	// ---------------------------------------------------------------- inbox

	record EmailCard(long id, String fromName, String fromEmail, String subject, Instant receivedAt, String category,
			String company, String role, String summary, boolean needsReply, String deadline, String scamRisk,
			List<String> scamReasons, String status) {
	}

	record EmailDetail(EmailCard email, String body, String replyTo) {
	}

	private static final String COLUMNS = "id, from_name, from_email, subject, received_at, category, company, role, summary, needs_reply, deadline, scam_risk, scam_reasons, status";

	@GetMapping("/api/inbox")
	List<EmailCard> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "needs_reply") String filter) {
		String where = FILTERS.get(filter);
		if (where == null) {
			throw new BadRequestException("bad_filter", "Unknown filter.");
		}
		return jdbc.sql("SELECT " + COLUMNS + " FROM inbox_emails WHERE user_id = ?" + where + " ORDER BY received_at DESC NULLS LAST LIMIT 100")
			.param(userId(jwt)).query((rs, n) -> card(rs)).list();
	}

	@GetMapping("/api/inbox/{id}")
	EmailDetail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return jdbc.sql("SELECT " + COLUMNS + ", body, reply_to FROM inbox_emails WHERE id = ? AND user_id = ?")
			.params(id, userId(jwt))
			.query((rs, n) -> new EmailDetail(card(rs), rs.getString("body"), rs.getString("reply_to")))
			.optional()
			.orElseThrow(() -> new in.fresherpilot.common.NotFoundException("Email not found."));
	}

	@PostMapping("/api/inbox/{id}/draft")
	InboxService.Draft draft(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
		return inbox.draft(userId(jwt), id);
	}

	/** acknowledgeRisk is optional (null = false). */
	record SendRequest(@NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 5000) String body,
			Boolean acknowledgeRisk) {
	}

	/** The only way an email is ever sent: the user taps Send on text they have seen and can edit. */
	@PostMapping("/api/inbox/{id}/send")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void send(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody SendRequest req) {
		inbox.send(userId(jwt), id, req.subject(), req.body(), Boolean.TRUE.equals(req.acknowledgeRisk()));
	}

	record StatusRequest(@NotNull @Pattern(regexp = "NEW|DONE") String status) {
	}

	@PutMapping("/api/inbox/{id}/status")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void setStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody StatusRequest req) {
		inbox.setStatus(userId(jwt), id, req.status());
	}

	record CheckRequest(@Size(max = 320) String from, @Size(max = 320) String replyTo, @Size(max = 500) String subject,
			@NotBlank @Size(max = 10000) String body) {
	}

	/** Paste any job email or offer to check it for scam signs (no Gmail needed, nothing stored). */
	@PostMapping("/api/inbox/check")
	InboxService.CheckResult check(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CheckRequest req) {
		return inbox.check(userId(jwt), req.from(), req.replyTo(), req.subject(), req.body());
	}

	private static EmailCard card(ResultSet rs) throws SQLException {
		java.sql.Timestamp t = rs.getTimestamp("received_at");
		java.sql.Array reasons = rs.getArray("scam_reasons");
		return new EmailCard(rs.getLong("id"), rs.getString("from_name"), rs.getString("from_email"), rs.getString("subject"),
				t == null ? null : t.toInstant(), rs.getString("category"), rs.getString("company"), rs.getString("role"),
				rs.getString("summary"), rs.getBoolean("needs_reply"), rs.getString("deadline"), rs.getString("scam_risk"),
				reasons == null ? List.of() : List.of((String[]) reasons.getArray()), rs.getString("status"));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
