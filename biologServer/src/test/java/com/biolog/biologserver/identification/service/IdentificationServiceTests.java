package com.biolog.biologserver.identification.service;

import com.biolog.biologserver.identification.client.dto.PlantNetIdentificationResponse;
import com.biolog.biologserver.identification.client.PlantNetClient;
import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.identification.localization.KoreanSpeciesNameService;
import com.biolog.biologserver.storage.domain.PreparedImage;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdentificationServiceTests {
    @Test
    void mapsPlantNetResponseToApplicationResponse() {
        PlantNetClient client = mock(PlantNetClient.class);
        KoreanSpeciesNameService koreanSpeciesNameService = mock(KoreanSpeciesNameService.class);
        org.springframework.core.io.Resource image = new org.springframework.core.io.ByteArrayResource(new byte[]{9});
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        PreparedImage preparedImage = new PreparedImage(
                0, "pending/1/image.jpg", 1, 1, 1, 1);
        when(client.identifyResources(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.eq(List.of(PlantOrgan.AUTO)))).thenReturn(
                new PlantNetIdentificationResponse(
                        "2026-08-01",
                        "Acer palmatum Thunb.",
                        List.of(new PlantNetIdentificationResponse.Result(
                                0.91,
                                new PlantNetIdentificationResponse.Species(
                                        "Acer palmatum Thunb.",
                                        "Acer palmatum",
                                        List.of("Japanese maple")
                                ),
                                List.of(new PlantNetIdentificationResponse.RelatedImage(
                                        "leaf", "Botanist", "CC BY-SA", "Photo credit",
                                        new PlantNetIdentificationResponse.ImageUrls(
                                                "https://photos.test/o.jpg", "https://photos.test/m.jpg", "https://photos.test/s.jpg"
                                        )
                                ))
                        )),
                        List.of(new PlantNetIdentificationResponse.PredictedOrgan("leaf", 0.87)),
                        498
                )
        );
        when(koreanSpeciesNameService.localize(org.mockito.ArgumentMatchers.anyList()))
                .thenAnswer(invocation -> {
                    List<IdentificationResponse.Candidate> candidates = invocation.getArgument(0);
                    IdentificationResponse.Candidate candidate = candidates.getFirst();
                    return List.of(new IdentificationResponse.Candidate(
                            candidate.scientificName(),
                            candidate.scientificNameWithoutAuthor(),
                            "단풍나무",
                            candidate.englishName(),
                            "단풍나무",
                            candidate.commonNames(),
                            candidate.score(),
                            candidate.images()
                    ));
                });

        when(tokenService.create(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn("save-token");
        IdentificationResponse response = new IdentificationService(
                client, koreanSpeciesNameService, tokenService
        ).identifyStored(
                List.of(preparedImage), List.of(image),
                List.of(PlantOrgan.AUTO),
                1, Instant.now()
        );

        assertEquals("Acer palmatum Thunb.", response.bestMatch());
        assertEquals("Acer palmatum", response.bestMatchWithoutAuthor());
        assertEquals("단풍나무", response.bestMatchKoreanName());
        assertEquals("Acer palmatum Thunb.", response.candidates().getFirst().scientificName());
        assertEquals("Acer palmatum", response.candidates().getFirst().scientificNameWithoutAuthor());
        assertEquals("단풍나무", response.candidates().getFirst().koreanName());
        assertEquals(0.91, response.candidates().getFirst().score());
        assertEquals("https://photos.test/o.jpg", response.candidates().getFirst().images().getFirst().imageUrl());
        assertEquals("https://photos.test/s.jpg", response.candidates().getFirst().images().getFirst().thumbnailUrl());
        assertEquals(PlantOrgan.LEAF, response.predictedOrgans().getFirst().organ());
        assertEquals(498, response.remainingRequests());
        ArgumentCaptor<PendingIdentification> pendingCaptor = ArgumentCaptor.forClass(
                PendingIdentification.class
        );
        org.mockito.Mockito.verify(tokenService).create(
                pendingCaptor.capture(),
                org.mockito.ArgumentMatchers.anyLong()
        );
        assertEquals(IdentificationProvider.PLANTNET, pendingCaptor.getValue().provider());
        assertEquals("2026-08-01", pendingCaptor.getValue().modelVersion());
        assertTrue(pendingCaptor.getValue().candidates().getFirst().images().isEmpty());
        org.mockito.Mockito.verify(client).identifyResources(List.of(image), List.of(PlantOrgan.AUTO));
    }

    @Test
    void mapsMissingAndPartialImagesWithoutChangingValidImageOrder() {
        assertTrue(IdentificationService.mapImages(null).isEmpty());
        assertTrue(IdentificationService.mapImages(List.of()).isEmpty());
        var images = IdentificationService.mapImages(java.util.Arrays.asList(
                null,
                new PlantNetIdentificationResponse.RelatedImage("leaf", null, null, null, null),
                new PlantNetIdentificationResponse.RelatedImage("leaf", "One", "CC BY-SA", "Credit",
                        new PlantNetIdentificationResponse.ImageUrls(null, "https://photos.test/m.jpg", null)),
                new PlantNetIdentificationResponse.RelatedImage("flower", "Two", null, null,
                        new PlantNetIdentificationResponse.ImageUrls("not a url", null, "https://photos.test/s.jpg")),
                new PlantNetIdentificationResponse.RelatedImage("fruit", null, null, null,
                        new PlantNetIdentificationResponse.ImageUrls("javascript:invalid", null, null))
        ));
        assertEquals(2, images.size());
        assertEquals("https://photos.test/m.jpg", images.getFirst().thumbnailUrl());
        assertEquals("One", images.getFirst().author());
        assertEquals("https://photos.test/s.jpg", images.get(1).imageUrl());
        assertEquals("Two", images.get(1).author());
    }

    @Test
    void returnsNullBestMatchWithoutAuthorWhenThereAreNoCandidates() {
        PlantNetClient client = mock(PlantNetClient.class);
        KoreanSpeciesNameService koreanSpeciesNameService = mock(KoreanSpeciesNameService.class);
        org.springframework.core.io.Resource image = new org.springframework.core.io.ByteArrayResource(new byte[]{9});
        IdentificationSaveTokenService tokenService = mock(IdentificationSaveTokenService.class);
        PreparedImage preparedImage = new PreparedImage(
                0, "pending/1/image.jpg", 1, 1, 1, 1);
        when(client.identifyResources(org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.eq(List.of(PlantOrgan.AUTO)))).thenReturn(
                new PlantNetIdentificationResponse(
                        null,
                        List.of(),
                        List.of(),
                        498
                )
        );
        when(koreanSpeciesNameService.localize(List.of())).thenReturn(List.of());

        when(tokenService.create(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn("save-token");
        IdentificationResponse response = new IdentificationService(
                client, koreanSpeciesNameService, tokenService
        ).identifyStored(
                List.of(preparedImage), List.of(image),
                List.of(PlantOrgan.AUTO),
                1, Instant.now()
        );

        assertNull(response.bestMatchWithoutAuthor());
        assertNull(response.bestMatchKoreanName());
        assertEquals(List.of(), response.candidates());
    }
}
