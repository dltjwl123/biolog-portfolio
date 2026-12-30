package com.biolog.biologserver.identification.service;

import com.biolog.biologserver.identification.client.dto.PlantNetIdentificationResponse;
import com.biolog.biologserver.identification.client.PlantNetClient;
import com.biolog.biologserver.identification.domain.IdentificationProvider;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.dto.PendingIdentification;
import com.biolog.biologserver.identification.localization.KoreanSpeciesNameService;
import com.biolog.biologserver.storage.domain.PreparedImage;

import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import java.util.UUID;

@Service
public class IdentificationService {
    private static final long SAVE_TOKEN_EXPIRATION_SECONDS = 1800;
    private final PlantNetClient plantNetClient;
    private final KoreanSpeciesNameService koreanSpeciesNameService;
    private final IdentificationSaveTokenService saveTokenService;

    public IdentificationService(
            PlantNetClient plantNetClient,
            KoreanSpeciesNameService koreanSpeciesNameService,
            IdentificationSaveTokenService saveTokenService
    ) {
        this.plantNetClient = plantNetClient;
        this.koreanSpeciesNameService = koreanSpeciesNameService;
        this.saveTokenService = saveTokenService;
    }

    public IdentificationResponse identifyStored(List<PreparedImage> preparedImages,
            List<org.springframework.core.io.Resource> resources, List<PlantOrgan> organs,
            Integer userId, Instant capturedAt) {
        return buildResponse(UUID.randomUUID(), preparedImages, organs, userId, capturedAt,
                plantNetClient.identifyResources(resources, organs));
    }

    private IdentificationResponse buildResponse(UUID identificationId, List<PreparedImage> preparedImages,
            List<PlantOrgan> organs, Integer userId, Instant capturedAt,
            PlantNetIdentificationResponse plantNetResponse) {
        List<PlantNetIdentificationResponse.Result> results =
                plantNetResponse.results() == null ? List.of() : plantNetResponse.results();
        List<PlantNetIdentificationResponse.PredictedOrgan> predictedOrgans =
                plantNetResponse.predictedOrgans() == null ? List.of() : plantNetResponse.predictedOrgans();

        List<IdentificationResponse.Candidate> candidates = results.stream()
                .filter(result -> result.species() != null
                        && result.species().scientificName() != null
                        && result.species().scientificNameWithoutAuthor() != null)
                .map(result -> {
                    List<String> commonNames = result.species().commonNames() == null
                            ? List.of()
                            : List.copyOf(result.species().commonNames());
                    String englishName = commonNames.stream()
                            .filter(name -> name != null && !name.isBlank())
                            .findFirst()
                            .orElse(null);
                    return new IdentificationResponse.Candidate(
                            result.species().scientificName(),
                            result.species().scientificNameWithoutAuthor(),
                            null,
                            englishName,
                            com.biolog.biologserver.taxonomy.domain.SpeciesNames.of(
                                    null,
                                    englishName,
                                    result.species().scientificNameWithoutAuthor()
                            ).speciesName(),
                            commonNames,
                            result.score(),
                            mapImages(result.images())
                    );
                })
                .toList();
        candidates = koreanSpeciesNameService.localize(candidates);
        String bestMatchWithoutAuthor = candidates.isEmpty()
                ? null
                : candidates.getFirst().scientificNameWithoutAuthor();
        String bestMatchKoreanName = candidates.isEmpty()
                ? null
                : candidates.getFirst().koreanName();
        String bestMatchEnglishName = candidates.isEmpty()
                ? null
                : candidates.getFirst().englishName();
        String bestMatchSpeciesName = candidates.isEmpty()
                ? null
                : candidates.getFirst().speciesName();

        List<IdentificationResponse.PredictedOrgan> mappedPredictedOrgans = IntStream
                .range(0, predictedOrgans.size())
                .mapToObj(index -> {
                    PlantNetIdentificationResponse.PredictedOrgan predictedOrgan = predictedOrgans.get(index);
                    return new IdentificationResponse.PredictedOrgan(
                            index,
                            PlantOrgan.fromApiValue(predictedOrgan.organ()),
                            predictedOrgan.score()
                    );
                })
                .toList();

        PendingIdentification pendingIdentification = new PendingIdentification(
                identificationId,
                userId,
                IdentificationProvider.PLANTNET,
                plantNetResponse.version(),
                candidates.stream().map(IdentificationResponse.Candidate::withoutImages).toList(),
                IntStream.range(0, preparedImages.size())
                        .mapToObj(index -> {
                            PreparedImage image = preparedImages.get(index);
                            return new PendingIdentification.Photo(
                                    index,
                                    image.pendingKey(),
                                    organs.get(index),
                                    image.width(),
                                    image.height(),
                                    image.originalSize(),
                                    image.optimizedSize()
                            );
                        })
                        .toList(),
                0.0,
                0.0,
                0.0,
                capturedAt.toEpochMilli(),
                capturedAt.toEpochMilli(),
                true
        );
        String saveToken = saveTokenService.create(pendingIdentification, SAVE_TOKEN_EXPIRATION_SECONDS);

        return new IdentificationResponse(
                identificationId,
                saveToken,
                plantNetResponse.bestMatch(),
                bestMatchWithoutAuthor,
                bestMatchKoreanName,
                bestMatchEnglishName,
                bestMatchSpeciesName,
                candidates,
                mappedPredictedOrgans,
                plantNetResponse.remainingIdentificationRequests()
        );
    }

    static List<IdentificationResponse.CandidateImage> mapImages(
            List<PlantNetIdentificationResponse.RelatedImage> images
    ) {
        if (images == null) {
            return List.of();
        }
        return images.stream()
                .filter(image -> image != null && image.url() != null)
                .map(image -> {
                    String imageUrl = firstImageUrl(
                            image.url().originalUrl(), image.url().mediumUrl(), image.url().smallUrl());
                    String thumbnailUrl = firstImageUrl(
                            image.url().smallUrl(), image.url().mediumUrl(), image.url().originalUrl());
                    return new IdentificationResponse.CandidateImage(
                            thumbnailUrl, imageUrl, image.author(), image.license(), image.citation()
                    );
                })
                .filter(image -> image.imageUrl() != null)
                .toList();
    }

    private static String firstImageUrl(String... values) {
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            try {
                URI uri = URI.create(value);
                if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) {
                    return value;
                }
            } catch (IllegalArgumentException ignored) {
                // 잘못된 비교 사진 하나가 동정 결과 전체를 막지 않도록 건너뜁니다.
            }
        }
        return null;
    }
}
