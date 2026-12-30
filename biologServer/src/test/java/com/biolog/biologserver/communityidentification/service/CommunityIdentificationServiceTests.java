package com.biolog.biologserver.communityidentification.service;

import com.biolog.biologserver.challenge.dto.ChallengeAwareResponse;
import com.biolog.biologserver.challenge.dto.ChallengeUpdates;
import com.biolog.biologserver.challenge.service.ChallengeService;
import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.CommunityIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.dto.SaveCommunityIdentificationOpinionRequest;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationAggregateProjection;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.repository.ObservationRepository;
import com.biolog.biologserver.notification.service.NotificationService;
import com.biolog.biologserver.storage.service.ProfilePhotoStorage;
import com.biolog.biologserver.taxonomy.dto.TaxonResponse;
import com.biolog.biologserver.taxonomy.service.TaxonService;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CommunityIdentificationServiceTests {
    @Test
    void rejectsAnonymousAndOtherUsersReadingPrivateObservationOpinions() {
        for (Integer viewerId : new Integer[] {null, 1}) {
            Fixtures fixtures = new Fixtures();
            when(fixtures.observations.findById(fixtures.observationId))
                    .thenReturn(Optional.of(fixtures.observation));
            when(fixtures.observation.isInvisible()).thenReturn(true);

            ResponseStatusException exception = assertThrows(
                    ResponseStatusException.class,
                    () -> fixtures.service.findAll(fixtures.observationId, viewerId, null)
            );

            assertEquals(403, exception.getStatusCode().value());
            verifyNoInteractions(fixtures.opinions);
        }
    }

    @Test
    void allowsOwnerToReadPrivateObservationOpinions() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.observation.isInvisible()).thenReturn(true);
        when(fixtures.opinions.findPage(eq(fixtures.observationId), eq(false),
                isNull(), isNull(), any(Pageable.class))).thenReturn(List.of());
        when(fixtures.opinions.aggregateByObservationId(fixtures.observationId))
                .thenReturn(List.of());
        when(fixtures.opinions.findByObservationIdAndUserId(fixtures.observationId, 2))
                .thenReturn(Optional.empty());

        assertEquals(0, fixtures.service.findAll(fixtures.observationId, 2, null).totalOpinionCount());
    }

    @Test
    void rejectsCreatingOrUpdatingAnOpinionOnAnotherUsersPrivateObservation() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.observation.isInvisible()).thenReturn(true);
        SaveCommunityIdentificationOpinionRequest request =
                new SaveCommunityIdentificationOpinionRequest(123, null);

        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> fixtures.service.create(fixtures.observationId, fixtures.user, request))
                .getStatusCode().value());

        CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                fixtures.observation, fixtures.user,
                new TaxonResponse(123, "단풍나무", null, "Acer palmatum", "단풍나무"), null
        );
        markCreated(opinion);
        when(fixtures.opinions.findByIdAndObservationId(opinion.getId(), fixtures.observationId))
                .thenReturn(Optional.of(opinion));
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> fixtures.service.update(fixtures.observationId, opinion.getId(), fixtures.user, request))
                .getStatusCode().value());
        verifyNoInteractions(fixtures.taxa, fixtures.challenges, fixtures.notifications);
    }

    @Test
    void createsOneValidatedOpinionWithNameSnapshots() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.opinions.existsByObservationIdAndUserId(
                fixtures.observationId,
                1
        )).thenReturn(false);
        when(fixtures.taxa.requireActiveSpecies(123)).thenReturn(new TaxonResponse(
                123,
                "단풍나무",
                "Japanese maple",
                "Acer palmatum",
                "단풍나무"
        ));
        when(fixtures.opinions.saveAndFlush(any())).thenAnswer(invocation -> {
            CommunityIdentificationOpinion opinion = invocation.getArgument(0);
            markCreated(opinion);
            return opinion;
        });
        when(fixtures.user.getProfilePhotoPath()).thenReturn(
                "development/profile_photos/1/profile.jpg"
        );
        when(fixtures.user.getPublicProfilePhotoPath()).thenReturn(
                "development/profile_photos/1/profile.jpg"
        );
        when(fixtures.profilePhotos.createThumbnailReadUrl(
                "development/profile_photos/1/profile.jpg"
        )).thenReturn(URI.create("https://bucket.test/profile_photos/1/thumbnail.jpg"));

        ChallengeAwareResponse<CommunityIdentificationOpinionResponse> activityResponse =
                fixtures.service.create(
                        fixtures.observationId,
                        fixtures.user,
                        new SaveCommunityIdentificationOpinionRequest(
                                123,
                                "  잎 모양이 같아요  "
                        )
                );
        CommunityIdentificationOpinionResponse response = activityResponse.result();

        assertEquals("단풍나무", response.speciesName());
        assertEquals("Japanese maple", response.englishName());
        assertEquals("잎 모양이 같아요", response.description());
        assertEquals(1, response.identifierId());
        assertEquals(
                "https://bucket.test/profile_photos/1/thumbnail.jpg",
                response.identifierThumbnailUrl()
        );
        assertTrue(response.mine());
        verify(fixtures.notifications).createIdentificationOpinionNotification(any());
    }

    @Test
    void rejectsSecondOpinionForSameObservationAndUser() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.opinions.existsByObservationIdAndUserId(
                fixtures.observationId,
                1
        )).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.create(
                        fixtures.observationId,
                        fixtures.user,
                        new SaveCommunityIdentificationOpinionRequest(123, null)
                )
        );

        assertEquals(409, exception.getStatusCode().value());
    }

    @Test
    void onlyOwnerCanUpdateOrDeleteOpinion() {
        Fixtures fixtures = new Fixtures();
        User owner = user(1, "작성자");
        User stranger = user(2, "다른 사용자");
        CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                fixtures.observation,
                owner,
                new TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무"),
                null
        );
        markCreated(opinion);
        when(fixtures.opinions.findByIdAndObservationId(
                opinion.getId(),
                fixtures.observationId
        )).thenReturn(Optional.of(opinion));

        ResponseStatusException updateException = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.update(
                        fixtures.observationId,
                        opinion.getId(),
                        stranger,
                        new SaveCommunityIdentificationOpinionRequest(2, null)
                )
        );
        ResponseStatusException deleteException = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.delete(
                        fixtures.observationId,
                        opinion.getId(),
                        stranger
                )
        );

        assertEquals(403, updateException.getStatusCode().value());
        assertEquals(403, deleteException.getStatusCode().value());
    }

    @Test
    void returnsLatestTwentyCursorWithoutTopBadgeForTiedSpecies() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        List<CommunityIdentificationOpinion> opinions = new ArrayList<>();
        for (int index = 0; index < 21; index++) {
            CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                    fixtures.observation,
                    user(index + 1, "사용자" + index),
                    new TaxonResponse(10, "단풍나무", null, "Acer palmatum", "단풍나무"),
                    null
            );
            markCreated(opinion);
            opinions.add(opinion);
        }
        when(fixtures.opinions.findPage(
                eq(fixtures.observationId),
                eq(false),
                isNull(),
                isNull(),
                any(Pageable.class)
        )).thenReturn(opinions);
        List<CommunityIdentificationAggregateProjection> aggregates = List.of(
                aggregate(10, "단풍나무", "Acer palmatum", 2),
                aggregate(20, "은행나무", "Ginkgo biloba", 2),
                aggregate(30, "소나무", "Pinus densiflora", 1)
        );
        when(fixtures.opinions.aggregateByObservationId(fixtures.observationId))
                .thenReturn(aggregates);

        CommunityIdentificationOpinionsResponse response = fixtures.service.findAll(
                fixtures.observationId,
                null,
                null
        );

        assertEquals(20, response.opinions().size());
        assertNotNull(response.nextCursor());
        assertEquals(5, response.totalOpinionCount());
        assertTrue(response.aggregates().stream().noneMatch(aggregate -> aggregate.top()));
        verify(fixtures.opinions).findPage(
                eq(fixtures.observationId),
                eq(false),
                isNull(),
                isNull(),
                any(Pageable.class)
        );
    }

    @Test
    void assignsTopBadgeOnlyToUniqueLeadingSpecies() {
        CommunityIdentificationOpinionsResponse response = findAggregates(List.of(
                aggregate(10, "단풍나무", "Acer palmatum", 3),
                aggregate(20, "은행나무", "Ginkgo biloba", 1),
                aggregate(30, "소나무", "Pinus densiflora", 1)
        ));

        assertEquals(5, response.totalOpinionCount());
        assertTrue(response.aggregates().getFirst().top());
        assertEquals(1, response.aggregates().stream().filter(aggregate -> aggregate.top()).count());
    }

    @Test
    void doesNotAssignTopBadgeWhenEachSpeciesHasOneOpinion() {
        CommunityIdentificationOpinionsResponse response = findAggregates(List.of(
                aggregate(10, "단풍나무", "Acer palmatum", 1),
                aggregate(20, "은행나무", "Ginkgo biloba", 1),
                aggregate(30, "소나무", "Pinus densiflora", 1)
        ));

        assertEquals(3, response.totalOpinionCount());
        assertTrue(response.aggregates().stream().noneMatch(aggregate -> aggregate.top()));
    }

    @Test
    void assignsTopBadgeToSingleSpeciesAndHandlesNoOpinions() {
        CommunityIdentificationOpinionsResponse single = findAggregates(List.of(
                aggregate(10, "단풍나무", "Acer palmatum", 1)
        ));
        assertTrue(single.aggregates().getFirst().top());

        CommunityIdentificationOpinionsResponse empty = findAggregates(List.of());
        assertEquals(0, empty.totalOpinionCount());
        assertTrue(empty.aggregates().isEmpty());
    }

    private static CommunityIdentificationOpinionsResponse findAggregates(
            List<CommunityIdentificationAggregateProjection> aggregates
    ) {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.opinions.findPage(
                eq(fixtures.observationId), eq(false), isNull(), isNull(), any(Pageable.class)
        )).thenReturn(List.of());
        when(fixtures.opinions.aggregateByObservationId(fixtures.observationId))
                .thenReturn(aggregates);
        return fixtures.service.findAll(fixtures.observationId, null, null);
    }

    @Test
    void keepsDeletedObservationsOpinionsReadable() {
        Fixtures fixtures = new Fixtures();
        when(fixtures.observation.isDeleted()).thenReturn(true);
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.opinions.findPage(
                eq(fixtures.observationId),
                eq(false),
                isNull(),
                isNull(),
                any(Pageable.class)
        )).thenReturn(List.of());

        CommunityIdentificationOpinionsResponse response = fixtures.service.findAll(
                fixtures.observationId,
                null,
                null
        );

        assertEquals(0, response.totalOpinionCount());
        assertTrue(response.opinions().isEmpty());
    }

    @Test
    void rejectsOpinionWritesForDeletedObservation() {
        Fixtures fixtures = new Fixtures();
        User owner = user(1, "작성자");
        CommunityIdentificationOpinion opinion = CommunityIdentificationOpinion.create(
                fixtures.observation,
                owner,
                new TaxonResponse(1, "단풍나무", null, "Acer palmatum", "단풍나무"),
                null
        );
        markCreated(opinion);
        when(fixtures.observation.isDeleted()).thenReturn(true);
        when(fixtures.observations.findById(fixtures.observationId))
                .thenReturn(Optional.of(fixtures.observation));
        when(fixtures.opinions.findByIdAndObservationId(
                opinion.getId(),
                fixtures.observationId
        )).thenReturn(Optional.of(opinion));

        ResponseStatusException createException = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.create(
                        fixtures.observationId,
                        owner,
                        new SaveCommunityIdentificationOpinionRequest(2, null)
                )
        );
        ResponseStatusException updateException = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.update(
                        fixtures.observationId,
                        opinion.getId(),
                        owner,
                        new SaveCommunityIdentificationOpinionRequest(2, null)
                )
        );
        ResponseStatusException deleteException = assertThrows(
                ResponseStatusException.class,
                () -> fixtures.service.delete(
                        fixtures.observationId,
                        opinion.getId(),
                        owner
                )
        );

        assertEquals(410, createException.getStatusCode().value());
        assertEquals("삭제된 관찰내역입니다.", createException.getReason());
        assertEquals(410, updateException.getStatusCode().value());
        assertEquals(410, deleteException.getStatusCode().value());
    }

    private static CommunityIdentificationAggregateProjection aggregate(
            long taxonId,
            String koreanName,
            String scientificName,
            long count
    ) {
        CommunityIdentificationAggregateProjection projection =
                mock(CommunityIdentificationAggregateProjection.class);
        when(projection.getTaxonId()).thenReturn(taxonId);
        when(projection.getKoreanName()).thenReturn(koreanName);
        when(projection.getScientificName()).thenReturn(scientificName);
        when(projection.getOpinionCount()).thenReturn(count);
        return projection;
    }

    private static void markCreated(CommunityIdentificationOpinion opinion) {
        ReflectionTestUtils.invokeMethod(opinion, "onCreate");
    }

    private static User user(int id, String nickname) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getNickname()).thenReturn(nickname);
        return user;
    }

    private static final class Fixtures {
        private final UUID observationId = UUID.randomUUID();
        private final CommunityIdentificationOpinionRepository opinions =
                mock(CommunityIdentificationOpinionRepository.class);
        private final ObservationRepository observations = mock(ObservationRepository.class);
        private final TaxonService taxa = mock(TaxonService.class);
        private final ProfilePhotoStorage profilePhotos = mock(ProfilePhotoStorage.class);
        private final ChallengeService challenges = mock(ChallengeService.class);
        private final NotificationService notifications = mock(NotificationService.class);
        private final Observation observation = mock(Observation.class);
        private final User observer = CommunityIdentificationServiceTests.user(2, "관찰자");
        private final User user = CommunityIdentificationServiceTests.user(1, "작성자");
        private final CommunityIdentificationService service =
                new CommunityIdentificationService(
                        opinions,
                        observations,
                        taxa,
                        profilePhotos,
                        challenges,
                        notifications
                );

        private Fixtures() {
            when(observation.getUser()).thenReturn(observer);
            when(challenges.process(any()))
                    .thenReturn(ChallengeUpdates.empty());
        }
    }
}
