package com.biolog.biologserver.observation.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.dto.CreateObservationRequest;
import com.biolog.biologserver.observation.dto.ObservationAiCandidateResponse;
import com.biolog.biologserver.observation.dto.ObservationAiIdentificationResponse;
import com.biolog.biologserver.observation.dto.ObservationDetailPhotoResponse;
import com.biolog.biologserver.observation.dto.ObservationDetailResponse;
import com.biolog.biologserver.observation.dto.ObservationMapResponse;
import com.biolog.biologserver.observation.dto.RecentObservationsResponse;
import com.biolog.biologserver.observation.dto.UpdateObservationRequest;
import com.biolog.biologserver.observation.service.ObservationService;
import com.biolog.biologserver.user.domain.User;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ObservationControllerTests {
    private static final String AUTHORIZATION = "Bearer test-token";

    @Test
    void returnsPubliclyCacheableRecentObservations() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        RecentObservationsResponse recent = new RecentObservationsResponse(List.of());
        when(observationService.findRecent(5)).thenReturn(recent);
        ObservationController controller = new ObservationController(
                authenticatedUserService,
                observationService
        );

        ResponseEntity<RecentObservationsResponse> response = controller.findRecent(5);

        assertEquals(recent, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("max-age=15"));
        assertTrue(response.getHeaders().getCacheControl().contains("public"));
        verify(observationService).findRecent(5);
    }

    @Test
    void returnsPubliclyCacheableMapResponseForGuest() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        ObservationMapResponse mapResponse = new ObservationMapResponse(List.of());
        when(authenticatedUserService.findUserIfPresent(null)).thenReturn(null);
        when(observationService.findForMap(
                null, 37.497, 126.997, 37.503, 127.003, 19, "observations", null
        )).thenReturn(mapResponse);
        ObservationController controller = new ObservationController(
                authenticatedUserService, observationService
        );

        ResponseEntity<ObservationMapResponse> response = controller.findForMap(
                null, 37.497, 126.997, 37.503, 127.003, 19, "observations", null
        );

        assertEquals(mapResponse, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("max-age=15"));
        assertTrue(response.getHeaders().getCacheControl().contains("public"));
        assertEquals(
                List.of(HttpHeaders.AUTHORIZATION),
                response.getHeaders().getVary()
        );
    }

    @Test
    void returnsPrivateMapResponseForAuthenticatedUser() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        User user = mock(User.class);
        when(user.getId()).thenReturn(7);
        when(authenticatedUserService.findUserIfPresent(AUTHORIZATION)).thenReturn(user);
        when(observationService.findForMap(
                7, 37.497, 126.997, 37.503, 127.003, 19, "observations", null
        )).thenReturn(new ObservationMapResponse(List.of()));
        ObservationController controller = new ObservationController(
                authenticatedUserService, observationService
        );

        ResponseEntity<ObservationMapResponse> response = controller.findForMap(
                AUTHORIZATION, 37.497, 126.997, 37.503, 127.003, 19, "observations", null
        );

        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        assertTrue(response.getHeaders().getCacheControl().contains("private"));
    }

    @Test
    void rejectsProvidedInvalidTokenInsteadOfDowngradingToGuest() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        when(authenticatedUserService.findUserIfPresent("Bearer invalid"))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        ObservationController controller = new ObservationController(
                authenticatedUserService, mock(ObservationService.class)
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.findForMap(
                        "Bearer invalid",
                        37.497,
                        126.997,
                        37.503,
                        127.003,
                        19,
                        "observations",
                        null
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
    }

    @Test
    void returnsNonCacheableSignedImageDetailForGuest() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        UUID observationId = UUID.randomUUID();
        ObservationDetailResponse detail = new ObservationDetailResponse(
                observationId,
                "민들레",
                "Common dandelion",
                "민들레",
                "Taraxacum officinale",
                37.5,
                127.0,
                false,
                Instant.parse("2026-08-20T01:00:00Z"),
                false,
                false,
                9,
                "풀친구",
                "https://bucket.test/thumbnail.jpg",
                "https://bucket.test/photo.jpg?signature=test",
                List.of(new ObservationDetailPhotoResponse(
                        0,
                        "https://bucket.test/photo.jpg?signature=test",
                        PlantOrgan.FLOWER
                )),
                new ObservationAiIdentificationResponse(
                        "plantnet",
                        "2026-08-01",
                        0,
                        List.of(new ObservationAiCandidateResponse(
                                0,
                                "민들레",
                                "민들레",
                                "Common dandelion",
                                "Taraxacum officinale",
                                0.91
                        ))
                )
        );
        when(authenticatedUserService.findUserIfPresent(null)).thenReturn(null);
        when(observationService.findDetail(null, observationId)).thenReturn(detail);
        ObservationController controller = new ObservationController(
                authenticatedUserService, observationService
        );

        ResponseEntity<ObservationDetailResponse> response = controller.findDetail(
                null, observationId
        );

        assertEquals(detail, response.getBody());
        assertEquals(
                0.91,
                response.getBody().aiIdentification().candidates().getFirst().confidence()
        );
        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        assertTrue(response.getHeaders().getCacheControl().contains("private"));
    }

    @Test
    void keepsObservationCreationAuthenticated() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        User user = mock(User.class);
        CreateObservationRequest request = new CreateObservationRequest("save-token", 0);
        when(authenticatedUserService.requireUser(AUTHORIZATION)).thenReturn(user);
        ObservationController controller = new ObservationController(
                authenticatedUserService, observationService
        );

        controller.create(AUTHORIZATION, "idempotency-key-1", request);

        verify(authenticatedUserService).requireUser(AUTHORIZATION);
        verify(observationService).save(user, "idempotency-key-1", request);
    }

    @Test
    void updatesObservationWithAuthenticatedOwnerAndReturnsNoContent() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        User user = mock(User.class);
        UUID observationId = UUID.randomUUID();
        UpdateObservationRequest request = new UpdateObservationRequest(true);
        when(authenticatedUserService.requireUser(AUTHORIZATION)).thenReturn(user);
        ObservationController controller = new ObservationController(
                authenticatedUserService,
                observationService
        );

        ResponseEntity<Void> response = controller.update(
                AUTHORIZATION,
                observationId,
                request
        );

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authenticatedUserService).requireUser(AUTHORIZATION);
        verify(observationService).update(user, observationId, request);
    }

    @Test
    void deletesObservationWithAuthenticatedOwnerAndReturnsNoContent() {
        AuthenticatedUserService authenticatedUserService = mock(AuthenticatedUserService.class);
        ObservationService observationService = mock(ObservationService.class);
        User user = mock(User.class);
        UUID observationId = UUID.randomUUID();
        when(authenticatedUserService.requireUser(AUTHORIZATION)).thenReturn(user);
        ObservationController controller = new ObservationController(
                authenticatedUserService,
                observationService
        );

        ResponseEntity<Void> response = controller.delete(AUTHORIZATION, observationId);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authenticatedUserService).requireUser(AUTHORIZATION);
        verify(observationService).delete(user, observationId);
    }

}
