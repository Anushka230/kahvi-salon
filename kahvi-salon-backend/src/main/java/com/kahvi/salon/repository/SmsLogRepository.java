package com.kahvi.salon.repository;

import com.kahvi.salon.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.*;
import java.util.*;

public interface SmsLogRepository extends JpaRepository<SmsLog, UUID> {

    Optional<SmsLog> findByDedupeKey(String dedupeKey);
    boolean existsByDedupeKey(String dedupeKey);

    @Query("select l from SmsLog l where l.status = 'FAILED' and l.attempts < :maxAttempts and l.nextRetryAt <= :now order by l.createdAt")
    List<SmsLog> findRetryable(@Param("maxAttempts") int maxAttempts, @Param("now") Instant now);

    org.springframework.data.domain.Page<SmsLog> findAllByOrderByCreatedAtDesc(org.springframework.data.domain.Pageable pageable);
}
