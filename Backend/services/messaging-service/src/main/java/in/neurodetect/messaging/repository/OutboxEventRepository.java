package in.neurodetect.messaging.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import in.neurodetect.messaging.entity.OutboxEventRecord;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEventRecord, UUID> {

	@Query("""
			SELECT e FROM OutboxEventRecord e
			WHERE e.publishedAt IS NULL
			  AND e.attemptCount < 10
			  AND (e.nextRetryAt IS NULL OR e.nextRetryAt <= :now)
			ORDER BY e.createdAt ASC
			""")
	List<OutboxEventRecord> findPendingForDelivery(@Param("now") Instant now, Pageable pageable);
}
