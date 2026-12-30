package com.biolog.biologserver.user.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsPreview;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.service.MyIdentificationOpinionService;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.dto.ObservationCollectionPreview;
import com.biolog.biologserver.observation.dto.ObservationCollectionResponse;
import com.biolog.biologserver.observation.dto.ObservationCollectionSpeciesResponse;
import com.biolog.biologserver.observation.service.ObservationService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.dto.UserActivityPreviewResponse;
import com.biolog.biologserver.user.service.UserActivityAccessService;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserActivityControllerTests {
    @Test
    void returnsPublicCollectionForGuest() {
        Fixtures fixtures = new Fixtures();
        ObservationCollectionResponse expected = new ObservationCollectionResponse(
                0,
                0,
                List.of(),
                null
        );
        when(fixtures.observations.findCollection(7, null, "cursor-value"))
                .thenReturn(expected);

        ResponseEntity<ObservationCollectionResponse> response =
                fixtures.controller.findCollection(null, 7, "cursor-value");

        assertThat(response.getBody()).isSameAs(expected);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store, private");
        verify(fixtures.access).requireAccessible(7, null);
        verify(fixtures.observations).findCollection(7, null, "cursor-value");
    }

    @Test
    void returnsInvisibleOwnersOpinions() {
        Fixtures fixtures = new Fixtures();
        User owner = mock(User.class);
        MyIdentificationOpinionsResponse expected =
                new MyIdentificationOpinionsResponse(List.of(), null);
        when(owner.getId()).thenReturn(7);
        when(fixtures.authenticatedUsers.findUserIfPresent("Bearer token"))
                .thenReturn(owner);
        when(fixtures.opinions.findByUserId(7, 7, "cursor-value")).thenReturn(expected);

        ResponseEntity<MyIdentificationOpinionsResponse> response =
                fixtures.controller.findIdentificationOpinions(
                        "Bearer token",
                        7,
                        "cursor-value"
                );

        assertThat(response.getBody()).isSameAs(expected);
        verify(fixtures.access).requireAccessible(7, 7);
        verify(fixtures.opinions).findByUserId(7, 7, "cursor-value");
    }

    @Test
    void returnsOwnersActivityPreviewFromOneEndpoint() {
        Fixtures fixtures = new Fixtures();
        User owner = mock(User.class);
        ObservationCollectionPreview collection = new ObservationCollectionPreview(
                4,
                7,
                2,
                List.of()
        );
        MyIdentificationOpinionsPreview opinions = new MyIdentificationOpinionsPreview(
                5,
                List.of()
        );
        when(owner.getId()).thenReturn(7);
        when(fixtures.authenticatedUsers.findUserIfPresent("Bearer token"))
                .thenReturn(owner);
        when(fixtures.observations.findCollectionPreview(7, 7)).thenReturn(collection);
        when(fixtures.opinions.findPreviewByUserId(7, 7)).thenReturn(opinions);

        ResponseEntity<UserActivityPreviewResponse> response = fixtures.controller
                .findActivityPreview("Bearer token", 7);

        assertThat(response.getBody()).isEqualTo(new UserActivityPreviewResponse(
                4,
                7,
                2,
                List.of(),
                5,
                List.of()
        ));
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store, private");
        verify(fixtures.access).requireAccessible(7, 7);
        verify(fixtures.observations).findCollectionPreview(7, 7);
        verify(fixtures.opinions).findPreviewByUserId(7, 7);
    }

    @Test
    void returnsInvisibleOwnersCollectionSpeciesPage() {
        Fixtures fixtures = new Fixtures();
        User owner = mock(User.class);
        ObservationCollectionSpeciesResponse expected =
                new ObservationCollectionSpeciesResponse(
                        "민들레",
                        "Common dandelion",
                        "민들레",
                        "Taraxacum officinale",
                        0,
                        Instant.parse("2026-08-01T01:00:00Z"),
                        Instant.parse("2026-08-01T01:00:00Z"),
                        null,
                        List.of(),
                        null
                );
        when(owner.getId()).thenReturn(7);
        when(fixtures.authenticatedUsers.findUserIfPresent("Bearer token"))
                .thenReturn(owner);
        when(fixtures.observations.findCollectionSpecies(
                7,
                7,
                "Taraxacum officinale",
                "cursor-value"
        )).thenReturn(expected);

        ResponseEntity<ObservationCollectionSpeciesResponse> response =
                fixtures.controller.findCollectionSpecies(
                        "Bearer token",
                        7,
                        "Taraxacum officinale",
                        "cursor-value"
                );

        assertThat(response.getBody()).isSameAs(expected);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store, private");
        verify(fixtures.access).requireAccessible(7, 7);
        verify(fixtures.observations).findCollectionSpecies(
                7,
                7,
                "Taraxacum officinale",
                "cursor-value"
        );
    }

    private static final class Fixtures {
        private final AuthenticatedUserService authenticatedUsers =
                mock(AuthenticatedUserService.class);
        private final UserActivityAccessService access =
                mock(UserActivityAccessService.class);
        private final ObservationService observations = mock(ObservationService.class);
        private final MyIdentificationOpinionService opinions =
                mock(MyIdentificationOpinionService.class);
        private final UserActivityController controller = new UserActivityController(
                authenticatedUsers,
                access,
                observations,
                opinions
        );
    }
}
