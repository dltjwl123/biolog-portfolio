package com.biolog.biologserver.notification.service;

import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.notification.domain.Notification;
import com.biolog.biologserver.notification.dto.NotificationResponse;
import com.biolog.biologserver.notification.event.IdentificationOpinionNotificationCreatedEvent;
import com.biolog.biologserver.notification.repository.NotificationRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTests {
    @Test
    void createsNotificationForAnotherUsersObservation() {
        NotificationRepository repository = mock(NotificationRepository.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        NotificationService service = new NotificationService(repository, eventPublisher);
        User observer = user(1, "관찰자");
        User identifier = user(2, "동정자");
        Observation observation = observation(observer);
        CommunityIdentificationOpinion opinion = opinion(observation, identifier);

        when(repository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.createIdentificationOpinionNotification(opinion);

        ArgumentCaptor<Notification> savedNotification = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(savedNotification.capture());
        assertSame(opinion, savedNotification.getValue().getIdentificationOpinion());
        NotificationResponse response = NotificationResponse.from(savedNotification.getValue());
        assertEquals(opinion.getId(), response.opinionId());
        assertFalse(response.opinionDeleted());
        verify(eventPublisher).publishEvent(
                any(IdentificationOpinionNotificationCreatedEvent.class)
        );
    }

    @Test
    void skipsExistingNotificationWhenDeletedOpinionIsRecreated() {
        NotificationRepository repository = mock(NotificationRepository.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        NotificationService service = new NotificationService(repository, eventPublisher);
        CommunityIdentificationOpinion opinion = opinion(observation(user(1, "관찰자")), user(2, "동정자"));
        opinion.delete();
        opinion.restoreAfterUserDeletion(
                new TaxonResponse(2, "은행나무", null, "Ginkgo biloba", "은행나무"), null
        );
        when(repository.existsByIdentificationOpinion_Id(opinion.getId())).thenReturn(true);

        service.createIdentificationOpinionNotification(opinion);

        verify(repository, never()).save(any(Notification.class));
        verify(eventPublisher, never()).publishEvent(any(IdentificationOpinionNotificationCreatedEvent.class));
    }

    @Test
    void skipsNotificationForOwnObservation() {
        NotificationRepository repository = mock(NotificationRepository.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        NotificationService service = new NotificationService(repository, eventPublisher);
        User observer = user(1, "관찰자");
        Observation observation = observation(observer);
        CommunityIdentificationOpinion opinion = opinion(observation, observer);

        service.createIdentificationOpinionNotification(opinion);

        verify(repository, never()).save(any(Notification.class));
        verify(eventPublisher, never()).publishEvent(
                any(IdentificationOpinionNotificationCreatedEvent.class)
        );
    }

    private static CommunityIdentificationOpinion opinion(
            Observation observation,
            User identifier
    ) {
        CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                observation,
                identifier,
                new TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무"),
                null
        );
        ReflectionTestUtils.invokeMethod(opinion, "onCreate");
        return opinion;
    }

    private static Observation observation(User observer) {
        Observation observation = mock(Observation.class);
        when(observation.getId()).thenReturn(UUID.randomUUID());
        when(observation.getUser()).thenReturn(observer);
        when(observation.getSelectedScientificNameWithoutAuthor()).thenReturn("Acer palmatum");
        return observation;
    }

    private static User user(int id, String nickname) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getNickname()).thenReturn(nickname);
        return user;
    }
}
