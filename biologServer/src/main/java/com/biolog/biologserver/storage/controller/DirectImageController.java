package com.biolog.biologserver.storage.controller;

import com.biolog.biologserver.auth.common.service.AuthenticatedUserService;
import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.IdentificationResponse;
import com.biolog.biologserver.identification.service.IdentificationService;
import com.biolog.biologserver.storage.domain.PreparedImage;
import com.biolog.biologserver.storage.service.DirectImageUploadService;
import com.biolog.biologserver.storage.service.DirectImageUploadService.Purpose;
import com.biolog.biologserver.user.dto.UserProfileResponse;
import com.biolog.biologserver.user.service.UserProfileService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

@RestController
public class DirectImageController {
    private final AuthenticatedUserService auth;
    private final DirectImageUploadService uploads;
    private final UserProfileService profiles;
    private final IdentificationService identifications;

    public DirectImageController(AuthenticatedUserService auth, DirectImageUploadService uploads,
                                  UserProfileService profiles, IdentificationService identifications) {
        this.auth = auth;
        this.uploads = uploads;
        this.profiles = profiles;
        this.identifications = identifications;
    }

    public record ProfileRequest(String description, boolean removeProfilePhoto,
                                 boolean isActivityInvisible, UUID uploadSessionId) {}
    public record IdentifyRequest(UUID uploadSessionId, List<PlantOrgan> organs, Instant capturedAt) {}

    @PostMapping(path = "/api/image-upload-sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public DirectImageUploadService.IssueResponse issue(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                                       @RequestBody DirectImageUploadService.IssueRequest request) {
        return uploads.issue(auth.requireUser(authorization).getId(), request);
    }

    @PatchMapping(path = "/api/users/me/profile", consumes = MediaType.APPLICATION_JSON_VALUE)
    public UserProfileResponse update(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                      @RequestBody ProfileRequest request) {
        Integer userId = auth.requireUser(authorization).getId();
        if (request.description() == null || request.removeProfilePhoto() && request.uploadSessionId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "프로필 변경 요청이 올바르지 않습니다.");
        }
        if (request.uploadSessionId() == null) {
            return profiles.updateSaved(userId, request.description(), null,
                    request.removeProfilePhoto(), request.isActivityInvisible());
        }
        return uploads.consume(userId, request.uploadSessionId(), Purpose.PROFILE, request,
                UserProfileResponse.class, images -> {
                    String key = images.getFirst().key().replace("/pending/", "/profile_photos/");
                    String thumbnailKey = key.substring(0, key.lastIndexOf('/') + 1) + "thumbnail.jpg";
                    try {
                        uploads.copy(images.getFirst().key(), key, "saved");
                        uploads.copy(images.get(1).key(), thumbnailKey, "saved");
                        return profiles.updateSaved(userId, request.description(), key,
                                false, request.isActivityInvisible());
                    } catch (RuntimeException exception) {
                        uploads.deleteQuietly(key);
                        uploads.deleteQuietly(thumbnailKey);
                        throw exception;
                    }
                });
    }

    @PostMapping(path = "/api/identifications", consumes = MediaType.APPLICATION_JSON_VALUE)
    public IdentificationResponse identify(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                            @RequestBody IdentifyRequest request) {
        Integer userId = auth.requireUser(authorization).getId();
        if (request.uploadSessionId() == null || request.organs() == null || request.organs().isEmpty() || request.organs().size() > 5
                || request.organs().stream().anyMatch(java.util.Objects::isNull)
                || request.capturedAt() == null || request.capturedAt().isAfter(Instant.now().plusSeconds(300))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "동정 요청이 올바르지 않습니다.");
        }
        // The shared Jackson 2 mapper does not register Java time modules; fingerprint epoch metadata explicitly.
        return uploads.consume(userId, request.uploadSessionId(), Purpose.IDENTIFICATION,
                java.util.Map.of("uploadSessionId", request.uploadSessionId(), "organs", request.organs(),
                        "capturedAt", request.capturedAt().toEpochMilli()),
                IdentificationResponse.class, images -> {
                    if (images.size() != request.organs().size()) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사진과 부위 개수가 일치하지 않습니다.");
                    }
                    List<PreparedImage> prepared = IntStream.range(0, images.size()).mapToObj(index -> {
                        var image = images.get(index);
                        return new PreparedImage(index, image.key(), image.width(), image.height(),
                                image.originalBytes(), image.bytes());
                    }).toList();
                    return identifications.identifyStored(prepared, images.stream().map(uploads::resource).toList(),
                            request.organs(), userId, request.capturedAt());
                });
    }
}
