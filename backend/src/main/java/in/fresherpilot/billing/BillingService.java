package in.fresherpilot.billing;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.user.AppUser;
import in.fresherpilot.user.UserService;

/**
 * Pro passes: order → Cashfree checkout → we ask Cashfree whether the order has a successful payment of the right amount
 * → 30 more days of Pro. The browser and the webhook only tell us to check; Cashfree's API is the proof. Idempotent.
 */
@Service
public class BillingService {

	private static final Logger log = LoggerFactory.getLogger(BillingService.class);

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	public enum Feature {

		/** More than the free monthly mock interviews. */
		INTERVIEWS,
		/** The Chrome extension. */
		EXTENSION

	}

	public record Plan(boolean available, boolean live, boolean pro, Instant proUntil, int priceRupees, int days, int freeInterviewsPerMonth,
			int interviewsThisMonth, List<Paid> payments) {
	}

	public record Paid(String paymentId, int amountRupees, Instant paidAt, int days) {
	}

	/** mode = "production" or "sandbox", for Cashfree's browser SDK. */
	public record Checkout(String mode, String orderId, String paymentSessionId, int amount) {
	}

	private final BillingProperties props;

	private final CashfreeClient cashfree;

	private final String frontendUrl;

	private final TransactionTemplate tx;

	private final JdbcClient jdbc;

	private final UserService users;

	private final AuditService audit;

	BillingService(BillingProperties props, CashfreeClient cashfree, JdbcClient jdbc, UserService users, AuditService audit,
			in.fresherpilot.auth.AuthProperties auth, PlatformTransactionManager txManager) {
		this.props = props;
		this.tx = new TransactionTemplate(txManager);
		this.cashfree = cashfree;
		this.frontendUrl = auth.frontendUrl();
		this.jdbc = jdbc;
		this.users = users;
		this.audit = audit;
	}

	public Plan plan(UUID userId) {
		Instant until = proUntil(userId);
		List<Paid> paid = jdbc.sql("SELECT payment_id, amount, paid_at, days FROM payments WHERE user_id = ? AND status = 'PAID' ORDER BY paid_at DESC")
			.param(userId).query((rs, n) -> new Paid(rs.getString(1), rs.getInt(2) / 100, rs.getTimestamp(3).toInstant(), rs.getInt(4))).list();
		return new Plan(props.enabled(), props.live(), isPro(userId), until, props.pricePaise() / 100, props.passDays(), props.freeInterviewsPerMonth(),
				interviewsThisMonth(userId), paid);
	}

	public boolean isPro(UUID userId) {
		Instant until = proUntil(userId);
		return until != null && until.isAfter(Instant.now());
	}

	/** Free users get the core app; these limits apply only when payments are switched on. */
	public void require(UUID userId, Feature feature) {
		if (!props.enabled() || isPro(userId)) {
			return;
		}
		boolean blocked = switch (feature) {
			case EXTENSION -> true;
			case INTERVIEWS -> interviewsThisMonth(userId) >= props.freeInterviewsPerMonth();
		};
		if (blocked) {
			throw new ProRequiredException(feature == Feature.EXTENSION
					? "The Chrome extension is part of NoScamBro Pro."
					: "You've used this month's " + props.freeInterviewsPerMonth() + " free mock interviews. Pro has unlimited practice.");
		}
	}

	/** phone: 10-digit Indian mobile number; Cashfree requires one on every order. */
	public Checkout checkout(UUID userId, String phone, String notifyUrl) {
		if (!props.enabled()) {
			throw new BadRequestException("payments_off", "Payments aren't switched on here yet.");
		}
		AppUser u = users.get(userId);
		String orderId = "nsb_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
		jdbc.sql("INSERT INTO payments (user_id, order_id, amount, currency, status, days, live) VALUES (?, ?, ?, 'INR', 'CREATED', ?, ?)")
			.params(userId, orderId, props.pricePaise(), props.passDays(), props.live()).update();
		CashfreeClient.Session session;
		try {
			session = cashfree.createOrder(orderId, props.pricePaise(),
					new CashfreeClient.Customer("u_" + userId.toString().replace("-", ""), u.getName(), u.getEmail(), phone),
					"NoScamBro Pro " + props.passDays() + " days", frontendUrl + "/pricing?order_id={order_id}", notifyUrl);
		}
		catch (RestClientException e) {
			log.warn("Cashfree order failed: {}", e.getMessage());
			jdbc.sql("UPDATE payments SET status = 'FAILED' WHERE order_id = ?").param(orderId).update();
			throw new BadRequestException("payment_unavailable", "Payments are not working right now. Nothing was charged. Please try again later.");
		}
		audit.record(userId, "PAYMENT_STARTED", orderId);
		return new Checkout(props.live() ? "production" : "sandbox", orderId, session.paymentSessionId(), props.pricePaise());
	}

	/** After checkout (or when the user comes back from a bank page): ask Cashfree whether this order was paid. */
	public Plan confirm(UUID userId, String orderId) {
		String owner = jdbc.sql("SELECT user_id::text FROM payments WHERE order_id = ?").param(orderId).query(String.class).optional().orElse(null);
		if (!userId.toString().equals(owner)) {
			audit.record(userId, "PAYMENT_REJECTED", orderId);
			throw new BadRequestException("payment_not_verified", "We couldn't confirm this payment. If money left your account, contact us and we'll sort it out.");
		}
		settle(orderId);
		return plan(userId);
	}

	/** Cashfree's own notice: covers people who close the app before it returns. Only a correct signature is read. */
	public void webhook(String body, String timestamp, String signature, String orderId) {
		if (!CashfreeClient.validWebhook(timestamp, body, signature, props.secretKey())) {
			throw new BadRequestException("bad_signature", "Bad signature.");
		}
		if (orderId != null && orderId.matches("nsb_[a-f0-9]{24}")) {
			settle(orderId);
		}
	}

	private void settle(String orderId) {
		java.util.Optional<CashfreeClient.Paid> paid;
		try {
			paid = cashfree.successfulPayment(orderId);
		}
		catch (RestClientException e) {
			log.warn("Cashfree status check failed for {}: {}", orderId, e.getMessage());
			return;
		}
		paid.ifPresent(p -> markPaid(orderId, p));
	}

	/** Runs in its own transaction, so the row lock really serialises the app's check and the webhook (no double 30 days). */
	void markPaid(String orderId, CashfreeClient.Paid p) {
		tx.executeWithoutResult(status -> markPaidLocked(orderId, p));
	}

	private void markPaidLocked(String orderId, CashfreeClient.Paid p) {
		record Row(UUID userId, int amount, String currency, String status, int days) {
		}
		Row row = jdbc.sql("SELECT user_id, amount, currency, status, days FROM payments WHERE order_id = ? FOR UPDATE").param(orderId)
			.query((rs, n) -> new Row(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getInt(5))).optional().orElse(null);
		if (row == null || "PAID".equals(row.status())) {
			return;
		}
		if (p.amountPaise() != row.amount() || !row.currency().equals(p.currency())) {
			log.error("Payment {} for order {} has amount {} {} but the order was {} {}", p.paymentId(), orderId, p.amountPaise(), p.currency(), row.amount(), row.currency());
			jdbc.sql("UPDATE payments SET status = 'MISMATCH', payment_id = ? WHERE order_id = ?").params(p.paymentId(), orderId).update();
			return;
		}
		jdbc.sql("UPDATE payments SET status = 'PAID', payment_id = ?, paid_at = now() WHERE order_id = ?").params(p.paymentId(), orderId).update();
		if (row.userId() != null) {
			// Paying early adds to the time left; it never shortens it.
			jdbc.sql("UPDATE users SET pro_until = greatest(coalesce(pro_until, now()), now()) + (? * interval '1 day') WHERE id = ?")
				.params(row.days(), row.userId()).update();
			audit.record(row.userId(), "PAYMENT_PAID", p.paymentId());
		}
	}

	private Instant proUntil(UUID userId) {
		return jdbc.sql("SELECT pro_until FROM users WHERE id = ?").param(userId).query(Timestamp.class).optional().map(Timestamp::toInstant).orElse(null);
	}

	/** Only interviews with at least one answer count: opening the screen to look around costs nothing. */
	private int interviewsThisMonth(UUID userId) {
		LocalDate first = LocalDate.now(IST).withDayOfMonth(1);
		return jdbc.sql("SELECT count(*) FROM interviews i WHERE i.user_id = ? AND i.created_at >= ? AND EXISTS (SELECT 1 FROM interview_questions q WHERE q.interview_id = i.id AND q.answer IS NOT NULL)").params(userId, Timestamp.from(first.atStartOfDay(IST).toInstant()))
			.query(Integer.class).single();
	}

}
