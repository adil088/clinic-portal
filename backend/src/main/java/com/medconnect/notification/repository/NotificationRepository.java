package com.medconnect.notification.repository;

import com.medconnect.notification.NotificationStatus;
import com.medconnect.notification.entity.Notification;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    Optional<Notification> findByIdempotencyKey(String key);

    /** Held until commit, so parallel callers with one key wait for each other instead of colliding. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:key, 1))) l", nativeQuery = true)
    int lockKey(String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> lockById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.providerMessageId = :wamid")
    Optional<Notification> lockByProviderMessageId(String wamid);

    Optional<Notification> findByProviderMessageId(String wamid);

    @Query("""
            select n from Notification n where n.clinicId = :clinicId and n.status in :statuses
            order by n.createdAt desc
            """)
    Page<Notification> list(UUID clinicId, List<NotificationStatus> statuses, Pageable pageable);

    /** A worker died between claiming and finishing these. */
    @Query(value = """
            SELECT * FROM notification WHERE status = 'SENDING' AND last_attempt_at < :before
            LIMIT 200 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Notification> lockStuck(Instant before);
}
