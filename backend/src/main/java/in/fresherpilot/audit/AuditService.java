package in.fresherpilot.audit;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Append-only record of every agent/user action: who, what, when. Never stores resume or email content. */
@Service
public class AuditService {

	private static final int MAX_DETAIL = 500;

	private final AuditLogRepository repo;

	AuditService(AuditLogRepository repo) {
		this.repo = repo;
	}

	@Transactional
	public void record(UUID userId, String action, String detail) {
		String safe = detail == null ? null : detail.substring(0, Math.min(detail.length(), MAX_DETAIL));
		repo.save(new AuditLog(userId, action, safe));
	}

	@Transactional(readOnly = true)
	public List<String> actionsFor(UUID userId) {
		return repo.findByUserIdOrderByCreatedAtDesc(userId).stream().map(AuditLog::getAction).toList();
	}

}
