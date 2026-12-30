package com.biolog.biologserver.notification.repository;

import com.biolog.biologserver.notification.domain.Notification;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    boolean existsByIdentificationOpinion_Id(UUID identificationOpinionId);

    @Query("""
            select notification
            from Notification notification
            left join fetch notification.actor
            left join fetch notification.observation observation
            left join fetch notification.identificationOpinion
            where notification.recipient.id = :recipientId
              and (
                    :hasCursor = false
                    or notification.createdAt < :cursorCreatedAt
                    or (
                        notification.createdAt = :cursorCreatedAt
                        and notification.id < :cursorId
                    )
              )
            order by notification.createdAt desc, notification.id desc
            """)
    List<Notification> findPage(
            @Param("recipientId") Integer recipientId,
            @Param("hasCursor") boolean hasCursor,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            Pageable pageable
    );

    long countByRecipientIdAndReadAtIsNull(Integer recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification notification
            set notification.readAt = :readAt
            where notification.recipient.id = :recipientId
              and notification.readAt is null
              and notification.createdAt <= :readAt
            """)
    int markAllRead(
            @Param("recipientId") Integer recipientId,
            @Param("readAt") Instant readAt
    );

    Optional<Notification> findByIdAndRecipientId(UUID id, Integer recipientId);
}
