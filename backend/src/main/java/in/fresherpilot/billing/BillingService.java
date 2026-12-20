package in.fresherpilot.billing;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import in.fresherpilot.audit.AuditService;
import in.fresherpilot.common.BadRequestException;
import in.fresherpilot.user.AppUser;
import in.fresherpilot.user.UserService;

/**
 * Pro passes paid by UPI to the owner's business QR. The payer types the 12-digit UTR from their UPI app; the owner
 * checks the money arrived and approves, which adds 30 days. One UTR unlocks one order (UNIQUE payment_id). Approving
 * twice never adds time twice.
 */
@Service
@EnableConfigurationProperties(BillingProperties.class)
public class BillingService {

	private static final Logger log = LoggerFactory.getLogger(BillingService.class);

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	public enum Feature {

		/** More than the free monthly mock interviews. */
		INTERVIEWS,
		/** The Chrome extension. */
		EXTENSION

	}

	/** pendingSince: a UTR is waiting for the owner's check. rejectedAt: the latest claim was refused (after any payment). */
	public record Plan(boolean available, boolean live, boolean pro, Instant proUntil, int priceRupees, int days, int freeInterviewsPerMonth,
			int interviewsThisMonth, List<Paid> payments, Instant pendingSince, Instant rejectedAt, boolean admin) {
	}

	public record Paid(String paymentId, int amountRupees, Instant paidAt, int days) {
	}

	/** upiLink opens the payer's UPI app with everything filled in; the note carries the order id for matching. */
	public record Checkout(String orderId, String upiId, String payeeName, int amount, String upiLink) {
	}

	/** A claim for the owner to check: find this UTR and amount in the business UPI app. */
	public record Claim(String orderId, String utr, int amountRupees, String email, String name, Instant claimedAt) {
	}

	private final BillingProperties props;

	private final TransactionTemplate tx;

	private final JdbcClient jdbc;

	private final UserService users;

	private final AuditService audit;

	BillingService(BillingProperties props, JdbcClient jdbc, UserService users, AuditService audit, PlatformTransactionManager txManager) {
		this.props = props;
		this.tx = new TransactionTemplate(txManager);
		this.jdbc = jdbc;
		this.users = users;
		this.audit = audit;
	}

	public Plan plan(UUID userId) {
		Instant until = proUntil(userId);
		List<Paid> paid = jdbc.sql("SELECT payment_id, amount, paid_at, days FROM payments WHERE user_id = ? AND status = 'PAID' ORDER BY paid_at DESC")
			.param(userId).query((rs, n) -> new Paid(rs.getString(1), rs.getInt(2) / 100, rs.getTimestamp(3).toInstant(), rs.getInt(4))).list();
		Instant pending = jdbc.sql("SELECT max(claimed_at) FROM payments WHERE user_id = ? AND status = 'CLAIMED'").param(userId)
			.query(Timestamp.class).optional().map(Timestamp::toInstant).orElse(null);
		Instant rejected = jdbc.sql("""
				SELECT max(claimed_at) FROM payments WHERE user_id = ? AND status = 'REJECTED'
				  AND claimed_at > coalesce((SELECT max(paid_at) FROM payments WHERE user_id = ? AND status = 'PAID'), 'epoch')
				""").params(userId, userId).query(Timestamp.class).optional().map(Timestamp::toInstant).orElse(null);
		return new Plan(props.enabled(), props.live(), isPro(userId), until, props.pricePaise() / 100, props.passDays(), props.freeInterviewsPerMonth(),
				interviewsThisMonth(userId), paid, pending, pending == null ? rejected : null, isAdmin(users.get(userId).getEmail()));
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

	/** Reuses the user's open order, so opening the pay screen again doesn't pile up rows. */
	public Checkout checkout(UUID userId) {
		if (!props.enabled()) {
			throw new BadRequestException("payments_off", "Payments aren't switched on here yet.");
		}
		String orderId = jdbc.sql("""
				SELECT order_id FROM payments WHERE user_id = ? AND status = 'CREATED' AND created_at > now() - interval '1 day'
				ORDER BY created_at DESC LIMIT 1""").param(userId).query(String.class).optional().orElse(null);
		if (orderId == null) {
			orderId = "nsb_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
			jdbc.sql("INSERT INTO payments (user_id, order_id, amount, currency, status, days, live) VALUES (?, ?, ?, 'INR', 'CREATED', ?, true)")
				.params(userId, orderId, props.pricePaise(), props.passDays()).update();
			audit.record(userId, "PAYMENT_STARTED", orderId);
		}
		String amount = java.math.BigDecimal.valueOf(props.pricePaise(), 2).toPlainString();
		String note = "NoScamBro Pro " + orderId.substring(4, 12);
		String link = "upi://pay?pa=" + enc(props.upiId().strip()) + "&pn=" + enc(payee()) + "&am=" + amount + "&cu=INR&tn=" + enc(note);
		return new Checkout(orderId, props.upiId().strip(), payee(), props.pricePaise(), link);
	}

	/** The payer says "I've paid" (the UTR may be null). Nothing unlocks until the owner checks the money arrived. */
	public Plan claim(UUID userId, String orderId, String utr) {
		String owner = jdbc.sql("SELECT user_id::text FROM payments WHERE order_id = ? AND status = 'CREATED'").param(orderId)
			.query(String.class).optional().orElse(null);
		if (!userId.toString().equals(owner)) {
			audit.record(userId, "PAYMENT_REJECTED", orderId);
			throw new BadRequestException("payment_not_verified", "This payment can't be claimed. Start again from Pricing.");
		}
		try {
			jdbc.sql("UPDATE payments SET status = 'CLAIMED', payment_id = ?, claimed_at = now() WHERE order_id = ? AND status = 'CREATED'")
				.params(utr, orderId).update();
		}
		catch (org.springframework.dao.DuplicateKeyException e) {
			audit.record(userId, "PAYMENT_UTR_REUSED", orderId);
			throw new BadRequestException("utr_used", "This UTR has already been used. Check the 12-digit UTR in your UPI app.");
		}
		audit.record(userId, "PAYMENT_CLAIMED", orderId);
		return plan(userId);
	}

	/** For the owner: claims waiting for a check, oldest first. Anyone else gets "not found". */
	public List<Claim> claims(String adminEmail) {
		requireAdmin(adminEmail);
		return jdbc.sql("""
				SELECT p.order_id, p.payment_id, p.amount, u.email, u.name, p.claimed_at FROM payments p LEFT JOIN users u ON u.id = p.user_id
				WHERE p.status = 'CLAIMED' ORDER BY p.claimed_at""")
			.query((rs, n) -> new Claim(rs.getString(1), rs.getString(2), rs.getInt(3) / 100, rs.getString(4), rs.getString(5),
					rs.getTimestamp(6).toInstant()))
			.list();
	}

	/** The owner saw the money arrive: 30 more days of Pro. Approving twice does nothing the second time. */
	public void approve(String adminEmail, String orderId) {
		requireAdmin(adminEmail);
		tx.executeWithoutResult(status -> {
			record Row(UUID userId, String status, int days, String utr) {
			}
			Row row = jdbc.sql("SELECT user_id, status, days, payment_id FROM payments WHERE order_id = ? FOR UPDATE").param(orderId)
				.query((rs, n) -> new Row(rs.getObject(1, UUID.class), rs.getString(2), rs.getInt(3), rs.getString(4))).optional().orElse(null);
			if (row == null || !"CLAIMED".equals(row.status())) {
				return;
			}
			jdbc.sql("UPDATE payments SET status = 'PAID', paid_at = now(), reviewed_by = ? WHERE order_id = ?").params(adminEmail, orderId).update();
			if (row.userId() != null) {
				// Paying early adds to the time left; it never shortens it.
				jdbc.sql("UPDATE users SET pro_until = greatest(coalesce(pro_until, now()), now()) + (? * interval '1 day') WHERE id = ?")
					.params(row.days(), row.userId()).update();
				audit.record(row.userId(), "PAYMENT_PAID", row.utr() != null ? row.utr() : orderId);
			}
		});
	}

	/** No matching money: the claim is refused and its UTR freed (it may have been a typo). The user can try again. */
	public void reject(String adminEmail, String orderId) {
		requireAdmin(adminEmail);
		String user = jdbc.sql("UPDATE payments SET status = 'REJECTED', payment_id = NULL, reviewed_by = ? WHERE order_id = ? AND status = 'CLAIMED' RETURNING user_id::text")
			.params(adminEmail, orderId).query(String.class).optional().orElse(null);
		if (user != null) {
			audit.record(UUID.fromString(user), "PAYMENT_REJECTED", orderId);
		}
	}

	public boolean isAdmin(String email) {
		return props.enabled() && props.isAdmin(email);
	}

	private void requireAdmin(String email) {
		if (!isAdmin(email)) {
			throw new in.fresherpilot.common.NotFoundException("Not found.");
		}
	}

	private String payee() {
		return props.payeeName() == null || props.payeeName().isBlank() ? "NoScamBro" : props.payeeName().strip();
	}

	private static String enc(String s) {
		return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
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
