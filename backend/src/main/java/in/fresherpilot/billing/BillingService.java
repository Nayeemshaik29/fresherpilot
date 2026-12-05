package in.fresherpilot.billing;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.user.AppUser;
import in.fresherpilot.user.UserService;

/** Pro passes: order → Razorpay checkout → signature + payment check → 30 more days of Pro. Every step is idempotent. */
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

	public record Checkout(String keyId, String orderId, int amount, String currency, String name, String email) {
	}

	private final BillingProperties props;

	private final RazorpayClient razorpay;

	private final JdbcClient jdbc;

	private final UserService users;

	private final AuditService audit;

	BillingService(BillingProperties props, RazorpayClient razorpay, JdbcClient jdbc, UserService users, AuditService audit) {
		this.props = props;
		this.razorpay = razorpay;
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

	public Checkout checkout(UUID userId) {
		if (!props.enabled()) {
			throw new BadRequestException("payments_off", "Payments aren't switched on here yet.");
		}
		AppUser u = users.get(userId);
		RazorpayClient.Order order;
		try {
			order = razorpay.createOrder(props.pricePaise(), "pro-" + UUID.randomUUID().toString().substring(0, 18), Map.of("purpose", "NoScamBro Pro " + props.passDays() + " days"));
		}
		catch (RestClientException e) {
			log.warn("Razorpay order failed: {}", e.getMessage());
			throw new BadRequestException("payment_unavailable", "Payments are not working right now. Nothing was charged. Please try again later.");
		}
		jdbc.sql("INSERT INTO payments (user_id, order_id, amount, currency, status, days, live) VALUES (?, ?, ?, ?, 'CREATED', ?, ?)")
			.params(userId, order.id(), order.amount(), order.currency(), props.passDays(), props.live()).update();
		audit.record(userId, "PAYMENT_STARTED", order.id());
		return new Checkout(props.keyId(), order.id(), order.amount(), order.currency(), u.getName(), u.getEmail());
	}

	/** After checkout. The signature proves Razorpay sent it; fetching the payment proves it was really captured. */
	public Plan confirm(UUID userId, String orderId, String paymentId, String signature) {
		String owner = jdbc.sql("SELECT user_id::text FROM payments WHERE order_id = ?").param(orderId).query(String.class).optional().orElse(null);
		if (!userId.toString().equals(owner) || !RazorpayClient.validSignature(orderId + "|" + paymentId, signature, props.keySecret())) {
			audit.record(userId, "PAYMENT_REJECTED", orderId);
			throw new BadRequestException("payment_not_verified", "We couldn't confirm this payment. If money left your account, contact us and we'll sort it out.");
		}
		RazorpayClient.Payment p = razorpay.payment(paymentId);
		if (!orderId.equals(p.orderId())) {
			throw new BadRequestException("payment_not_verified", "We couldn't confirm this payment. If money left your account, contact us and we'll sort it out.");
		}
		if (!"captured".equals(p.status())) {
			// Authorized but not captured yet: the webhook finishes it in a few seconds.
			return plan(userId);
		}
		markPaid(orderId, p);
		return plan(userId);
	}

	/** Razorpay's own notice (order.paid / payment.captured): covers people who close the app before it returns. */
	public void webhook(String body, String signature, RazorpayClient.Payment p) {
		if (!RazorpayClient.validSignature(body, signature, props.webhookSecret())) {
			throw new BadRequestException("bad_signature", "Bad signature.");
		}
		if (p != null && "captured".equals(p.status()) && p.orderId() != null) {
			markPaid(p.orderId(), p);
		}
	}

	@Transactional
	void markPaid(String orderId, RazorpayClient.Payment p) {
		record Row(UUID userId, int amount, String currency, String status, int days) {
		}
		Row row = jdbc.sql("SELECT user_id, amount, currency, status, days FROM payments WHERE order_id = ? FOR UPDATE").param(orderId)
			.query((rs, n) -> new Row(rs.getObject(1, UUID.class), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getInt(5))).optional().orElse(null);
		if (row == null || "PAID".equals(row.status())) {
			return;
		}
		if (p.amount() != row.amount() || !row.currency().equals(p.currency())) {
			log.error("Payment {} for order {} has amount {} {} but the order was {} {}", p.id(), orderId, p.amount(), p.currency(), row.amount(), row.currency());
			jdbc.sql("UPDATE payments SET status = 'MISMATCH', payment_id = ? WHERE order_id = ?").params(p.id(), orderId).update();
			return;
		}
		jdbc.sql("UPDATE payments SET status = 'PAID', payment_id = ?, paid_at = now() WHERE order_id = ?").params(p.id(), orderId).update();
		if (row.userId() != null) {
			// Paying early adds to the time left; it never shortens it.
			jdbc.sql("UPDATE users SET pro_until = greatest(coalesce(pro_until, now()), now()) + (? * interval '1 day') WHERE id = ?")
				.params(row.days(), row.userId()).update();
			audit.record(row.userId(), "PAYMENT_PAID", p.id());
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
