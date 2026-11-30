package in.fresherpilot.audit;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

	List<AuditLog> findByUserIdOrderByCreatedAtDesc(UUID userId);

}
