package com.biolog.biologserver.notification.repository;

import com.biolog.biologserver.notification.domain.PushReceiptCheck;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PushReceiptCheckRepository extends JpaRepository<PushReceiptCheck, UUID> {
    List<PushReceiptCheck> findTop1000ByNextCheckAtLessThanEqualOrderByNextCheckAtAsc(
            Instant now
    );
}
