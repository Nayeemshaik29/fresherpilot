package in.fresherpilot.audit;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_log")
class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id")
	private UUID userId;

	@Column(nullable = false)
	private String action;

	private String detail;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected AuditLog() {
	}

	AuditLog(UUID userId, String action, String detail) {
		this.userId = userId;
		this.action = action;
		this.detail = detail;
		this.createdAt = Instant.now();
	}

	String getAction() {
		return action;
	}

	UUID getUserId() {
		return userId;
	}

}
