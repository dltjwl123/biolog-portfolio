package com.biolog.biologserver.communityidentification.service;

import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionResponse;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsPreview;
import com.biolog.biologserver.communityidentification.dto.MyIdentificationOpinionsResponse;
import com.biolog.biologserver.communityidentification.repository.CommunityIdentificationOpinionRepository;
import com.biolog.biologserver.communityidentification.repository.MyIdentificationOpinionProjection;
import com.biolog.biologserver.storage.service.ObservationImageStorage;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class MyIdentificationOpinionService {
    private static final int PAGE_SIZE = 20;
    private static final int QUERY_SIZE = PAGE_SIZE + 1;
    private static final int PREVIEW_SIZE = 3;
    private static final int MAX_CURSOR_LENGTH = 512;

    private final CommunityIdentificationOpinionRepository opinionRepository;
    private final ObservationImageStorage imageStorage;

    public MyIdentificationOpinionService(
            CommunityIdentificationOpinionRepository opinionRepository,
            ObservationImageStorage imageStorage
    ) {
        this.opinionRepository = opinionRepository;
        this.imageStorage = imageStorage;
    }

    @Transactional(readOnly = true)
    public MyIdentificationOpinionsResponse findByUserId(
            Integer userId,
            Integer viewerUserId,
            String encodedCursor
    ) {
        OpinionCursor cursor = decodeCursor(encodedCursor);
        List<MyIdentificationOpinionProjection> queried = opinionRepository.findMinePage(
                userId,
                viewerUserId,
                cursor != null,
                cursor == null ? null : cursor.createdAt(),
                cursor == null ? null : cursor.opinionId(),
                PageRequest.of(0, QUERY_SIZE)
        );
        boolean hasNextPage = queried.size() > PAGE_SIZE;
        List<MyIdentificationOpinionProjection> page = hasNextPage
                ? queried.subList(0, PAGE_SIZE)
                : queried;
        List<MyIdentificationOpinionResponse> entries = page.stream()
                .map(this::toResponse)
                .toList();
        String nextCursor = hasNextPage ? encodeCursor(page.getLast()) : null;
        return new MyIdentificationOpinionsResponse(entries, nextCursor);
    }

    @Transactional(readOnly = true)
    public MyIdentificationOpinionsPreview findPreviewByUserId(
            Integer userId,
            Integer viewerUserId
    ) {
        List<MyIdentificationOpinionResponse> entries = opinionRepository
                .findMinePage(
                        userId,
                        viewerUserId,
                        false,
                        null,
                        null,
                        PageRequest.of(0, PREVIEW_SIZE)
                )
                .stream()
                .map(this::toResponse)
                .toList();
        return new MyIdentificationOpinionsPreview(
                opinionRepository.countByUserId(userId),
                entries
        );
    }

    private MyIdentificationOpinionResponse toResponse(
            MyIdentificationOpinionProjection projection
    ) {
        return MyIdentificationOpinionResponse.from(
                projection,
                createSavedImageReadUrl(projection.getObservationPhotoKey())
        );
    }

    private String createSavedImageReadUrl(String photoKey) {
        return photoKey == null
                ? null
                : imageStorage.createSavedImageReadUrl(photoKey).toString();
    }

    private String encodeCursor(MyIdentificationOpinionProjection opinion) {
        String value = opinion.getCreatedAt() + "\n" + opinion.getOpinionId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private OpinionCursor decodeCursor(String encodedCursor) {
        if (encodedCursor == null) {
            return null;
        }
        if (encodedCursor.isBlank() || encodedCursor.length() > MAX_CURSOR_LENGTH) {
            throw invalidCursor();
        }
        try {
            String decoded = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            String[] parts = decoded.split("\\n", -1);
            if (parts.length != 2) {
                throw invalidCursor();
            }
            return new OpinionCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw invalidCursor();
        }
    }

    private static ResponseStatusException invalidCursor() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "유효한 내 의견 페이지 커서가 필요합니다."
        );
    }

    private record OpinionCursor(Instant createdAt, UUID opinionId) {
    }
}
