package com.biolog.biologserver.notification.repository;

import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.notification.domain.Notification;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest
@Transactional
class NotificationRepositoryIntegrationTests {
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationService notificationService;
    @Autowired private UserRepository userRepository;
    @Autowired private ObservationRepository observationRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired private com.biolog.biologserver.contentdeletion.ContentDeletionService deletion;
    @Autowired private org.springframework.transaction.support.TransactionTemplate transactions;
    @Autowired private com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository opinions;
    @Autowired private com.biolog.biologserver.moderation.repository.ModerationCaseRepository moderationCases;
    @Autowired private com.biolog.biologserver.moderation.repository.ContentReportRepository reports;
    @Autowired private com.biolog.biologserver.moderation.service.ModerationService moderation;

    @Test
    void opinionRelationStoresForeignKeyAndBecomesNullAfterOpinionDeletion() {
        User owner = userRepository.saveAndFlush(User.emailUser("relation-owner@example.com", "hashed", "relation-owner"));
        User actor = userRepository.saveAndFlush(User.emailUser("relation-actor@example.com", "hashed", "relation-actor"));
        Observation observation = observationRepository.saveAndFlush(observation(owner));
        var opinion = opinions.saveAndFlush(com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion.create(
                observation, actor, new com.biolog.biologserver.taxonomy.dto.TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무"), null));
        Notification notification = notificationRepository.saveAndFlush(Notification.identificationOpinion(
                owner, actor, observation, opinion, "단풍나무"));
        UUID opinionId = opinion.getId();
        Integer ownerId = owner.getId();
        entityManager.clear();

        org.junit.jupiter.api.Assertions.assertTrue(notificationRepository.existsByIdentificationOpinion_Id(opinionId));
        var response = notificationService.findAll(ownerId, null).notifications().getFirst();
        assertEquals(opinionId, response.opinionId());
        org.junit.jupiter.api.Assertions.assertFalse(response.opinionDeleted());

        jdbc.update("delete from community_identification_opinions where id = ?", opinionId);
        entityManager.clear();

        response = notificationService.markRead(notification.getId(), ownerId);
        assertNull(response.opinionId());
        org.junit.jupiter.api.Assertions.assertTrue(response.opinionDeleted());
        org.junit.jupiter.api.Assertions.assertFalse(response.observationDeleted());
        org.junit.jupiter.api.Assertions.assertFalse(notificationRepository.existsByIdentificationOpinion_Id(opinionId));
        assertEquals(notification.getId(), response.notificationId());
    }

    @Test
    void rollingBackDeletionRestoresObservationAndDoesNotLeaveCleanupRequest() {
        var isolated = new org.springframework.transaction.support.TransactionTemplate(transactions.getTransactionManager());
        isolated.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Observation saved = isolated.execute(status -> {
            User owner = userRepository.saveAndFlush(User.emailUser("rollback@example.com", "hashed", "rollback-owner"));
            return observationRepository.saveAndFlush(observation(owner));
        });
        try {
            isolated.executeWithoutResult(status -> {
                deletion.deleteObservation(saved.getId(), saved.getUser().getId());
                status.setRollbackOnly();
            });
            org.junit.jupiter.api.Assertions.assertTrue(observationRepository.existsById(saved.getId()));
            assertEquals(0, jdbc.queryForObject("select count(*) from content_deletion_requests where observation_id = ?", Integer.class, saved.getId()));
        } finally {
            isolated.executeWithoutResult(status -> jdbc.update("delete from users where id = ?", saved.getUser().getId()));
        }
    }

    @Test
    void deletingObservationKeepsNotificationAndDurableImageCleanupSurvivesFailure() {
        User owner = userRepository.saveAndFlush(User.emailUser("hard-owner@example.com", "hashed", "hard-owner"));
        User actor = userRepository.saveAndFlush(User.emailUser("hard-actor@example.com", "hashed", "hard-actor"));
        Observation observation = observationRepository.saveAndFlush(observation(owner));
        var opinion = opinions.saveAndFlush(com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion.create(
                observation, actor, new com.biolog.biologserver.taxonomy.dto.TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무"), "의견"));
        Notification notification = notificationRepository.saveAndFlush(Notification.identificationOpinion(
                owner, actor, observation, opinion, "단풍나무"));
        UUID observationId = observation.getId();
        var moderationCase = com.biolog.biologserver.moderation.domain.ModerationCase.create(
                com.biolog.biologserver.moderation.domain.ModerationTargetType.IDENTIFICATION_OPINION,
                opinion.getId().toString(), "{\"description\":\"원문\",\"photo\":\"사진\"}");
        moderationCase.registerReport(Instant.now());
        moderationCases.saveAndFlush(moderationCase);
        reports.saveAndFlush(com.biolog.biologserver.moderation.domain.ContentReport.create(
                moderationCase, owner, com.biolog.biologserver.moderation.domain.ReportReason.OTHER, "원문이 포함된 신고"));
        deletion.deleteObservation(observationId, owner.getId());
        entityManager.clear();
        var anonymized = moderationCases.findById(moderationCase.getId()).orElseThrow();
        assertEquals("{\"deleted\":true}", anonymized.getSnapshotJson());
        assertEquals(com.biolog.biologserver.moderation.domain.ModerationStatus.DELETED, anonymized.getStatus());
        assertNotNull(anonymized.getRetentionExpiresAt());
        assertNull(jdbc.queryForObject("select description from content_reports where case_id = ?", String.class, anonymized.getId()));
        assertNull(jdbc.queryForObject("select reporter_id from content_reports where case_id = ?", Integer.class, anonymized.getId()));
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> moderation.restore(anonymized.getId(), UUID.randomUUID(), "restore-probe", null));
        org.junit.jupiter.api.Assertions.assertFalse(observationRepository.existsById(observationId));
        org.junit.jupiter.api.Assertions.assertFalse(opinions.existsById(opinion.getId()));
        var response = notificationService.findAll(owner.getId(), null).notifications().getFirst();
        assertNull(response.observationId()); assertNull(response.opinionId());
        org.junit.jupiter.api.Assertions.assertTrue(response.observationDeleted());
        org.junit.jupiter.api.Assertions.assertTrue(response.opinionDeleted());
        assertEquals(notification.getId(), response.notificationId());
        UUID requestId = jdbc.queryForObject("select id from content_deletion_requests where observation_id = ?", UUID.class, observationId);
        var cleaner = org.mockito.Mockito.mock(com.biolog.biologserver.accountdeletion.service.UserObjectStorageCleaner.class);
        var worker = new com.biolog.biologserver.contentdeletion.ContentDeletionWorker(jdbc, transactions, cleaner);
        org.mockito.Mockito.doThrow(new IllegalStateException("failed")).doNothing().when(cleaner)
                .deleteObjectPrefix(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(requestId),
                        org.mockito.ArgumentMatchers.eq("CONTENT"), org.mockito.ArgumentMatchers.anyInt());
        worker.process(requestId);
        assertEquals("PENDING", jdbc.queryForObject("select status from content_deletion_requests where id = ?", String.class, requestId));
        assertEquals(1, jdbc.queryForObject("select attempt_count from content_deletion_requests where id = ?", Integer.class, requestId));
        jdbc.update("update content_deletion_requests set status = 'PROCESSING' where id = ?", requestId);
        worker.process(requestId); // A current claim prevents another worker from starting.
        assertEquals(1, jdbc.queryForObject("select attempt_count from content_deletion_requests where id = ?", Integer.class, requestId));
        jdbc.update("update content_deletion_requests set last_attempt_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(7200)), requestId);
        jdbc.update("delete from users where id = ?", owner.getId()); // Independent cleanup survives account removal.
        worker.retryPendingRequests();
        worker.process(requestId);
        assertEquals(0, jdbc.queryForObject("select count(*) from content_deletion_requests where id = ?", Integer.class, requestId));
        org.mockito.Mockito.verify(cleaner, org.mockito.Mockito.times(2)).deleteObjectPrefix(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(requestId),
                org.mockito.ArgumentMatchers.eq("CONTENT"), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void actorDeletionKeepsOtherUsersNotificationButRecipientDeletionRemovesIt() {
        User owner = userRepository.saveAndFlush(User.emailUser("null-owner@example.com", "hashed", "null-owner"));
        User actor = userRepository.saveAndFlush(User.emailUser("null-actor@example.com", "hashed", "null-actor"));
        Observation observation = observationRepository.saveAndFlush(observation(owner));
        Notification notification = notificationRepository.saveAndFlush(notification(owner, actor, observation));
        jdbc.update("delete from users where id = ?", actor.getId());
        entityManager.clear();
        var response = notificationService.markRead(notification.getId(), owner.getId());
        assertNull(response.actorId()); assertEquals("탈퇴한 사용자", response.actorNickname());
        org.junit.jupiter.api.Assertions.assertTrue(response.actorDeleted());
        org.junit.jupiter.api.Assertions.assertFalse(response.observationDeleted());
        jdbc.update("delete from users where id = ?", owner.getId());
        entityManager.clear();
        org.junit.jupiter.api.Assertions.assertFalse(notificationRepository.existsById(notification.getId()));
    }

    @Test
    void marksUnreadNotificationsAcrossPagesForOnlyTheRecipientAndPreservesReadTimes() {
        User recipient = userRepository.saveAndFlush(User.emailUser(
                "read-all@example.com", "hashed-password", "read-all-user"));
        User other = userRepository.saveAndFlush(User.emailUser(
                "read-all-other@example.com", "hashed-password", "read-all-other"));
        Observation observation = observationRepository.saveAndFlush(observation(recipient));
        Notification alreadyRead = notification(recipient, other, observation);
        alreadyRead.markRead();
        Instant originalReadAt = alreadyRead.getReadAt();
        notificationRepository.saveAndFlush(alreadyRead);
        Notification otherUnread = notificationRepository.saveAndFlush(notification(other, recipient, observation));
        for (int index = 0; index < 25; index++) {
            notificationRepository.save(notification(recipient, other, observation));
        }
        notificationRepository.flush();

        notificationService.markAllRead(recipient.getId());

        assertEquals(0, notificationRepository.countByRecipientIdAndReadAtIsNull(recipient.getId()));
        assertEquals(1, notificationRepository.countByRecipientIdAndReadAtIsNull(other.getId()));
        Instant storedReadAt = notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadAt();
        assertEquals(originalReadAt.toEpochMilli(), storedReadAt.toEpochMilli());
        assertNull(notificationRepository.findById(otherUnread.getId()).orElseThrow().getReadAt());
        notificationService.markAllRead(recipient.getId());
        assertEquals(storedReadAt, notificationRepository.findById(alreadyRead.getId()).orElseThrow().getReadAt());
        Notification newUnread = notificationRepository.saveAndFlush(notification(recipient, other, observation));
        assertNull(newUnread.getReadAt());
        assertEquals(1, notificationRepository.countByRecipientIdAndReadAtIsNull(recipient.getId()));
    }

    @Test
    void bulkReadLeavesNotificationsCreatedAfterTheCutoffUnread() {
        User recipient = userRepository.saveAndFlush(User.emailUser(
                "read-cutoff@example.com", "hashed-password", "read-cutoff-user"));
        User actor = userRepository.saveAndFlush(User.emailUser(
                "read-cutoff-actor@example.com", "hashed-password", "read-cutoff-actor"));
        Observation observation = observationRepository.saveAndFlush(observation(recipient));
        Instant cutoff = Instant.now().minusSeconds(10);
        Notification older = notification(recipient, actor, observation);
        notificationRepository.saveAndFlush(older);
        // createdAt is immutable in JPA; set the fixture timestamp directly in the database.
        entityManager.createQuery("update Notification n set n.createdAt = :createdAt where n.id = :id")
                .setParameter("createdAt", cutoff.minusSeconds(1)).setParameter("id", older.getId()).executeUpdate();
        Notification newer = notificationRepository.saveAndFlush(notification(recipient, actor, observation));

        assertEquals(1, notificationRepository.markAllRead(recipient.getId(), cutoff));
        assertNotNull(notificationRepository.findById(older.getId()).orElseThrow().getReadAt());
        assertNull(notificationRepository.findById(newer.getId()).orElseThrow().getReadAt());
    }

    private Notification notification(User recipient, User actor, Observation observation) {
        // Bulk-read fixtures represent notifications whose opinion has already been deleted.
        return Notification.identificationOpinion(recipient, actor, observation, null, "단풍나무");
    }

    private Observation observation(User owner) {
        UUID id = UUID.randomUUID();
        PendingIdentification pending = new PendingIdentification(
                id, owner.getId(), IdentificationProvider.PLANTNET, "2026-08-01",
                List.of(new IdentificationResponse.Candidate(
                        "Acer palmatum Thunb.", "Acer palmatum", "단풍나무", "Japanese maple",
                        "단풍나무", List.of(), 0.91)),
                List.of(), 37.5, 127.0, 5.0, 1_000, 900);
        return Observation.create(UUID.randomUUID(), owner, id.toString(), pending, 0, List.of(), false);
    }
}
