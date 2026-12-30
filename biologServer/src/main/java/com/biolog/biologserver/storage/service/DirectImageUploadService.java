package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;
import com.biolog.biologserver.storage.domain.ImageUploadSession;
import com.biolog.biologserver.storage.repository.ImageUploadSessionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

@Service
public class DirectImageUploadService {
    private static final Logger log = LoggerFactory.getLogger(DirectImageUploadService.class);
    private final S3Client s3;
    private final S3Presigner presigner;
    private final S3StorageProperties properties;
    private final ImageUploadSessionRepository sessionRepository;
    private final ObjectMapper mapper;
    private final org.springframework.transaction.support.TransactionTemplate transactions;

    public DirectImageUploadService(S3Client s3, S3Presigner presigner, S3StorageProperties properties,
                                    ImageUploadSessionRepository sessionRepository, ObjectMapper mapper,
                                    org.springframework.transaction.support.TransactionTemplate transactions) {
        this.s3 = s3;
        this.presigner = presigner;
        this.properties = properties;
        this.sessionRepository = sessionRepository;
        this.mapper = mapper;
        this.transactions = transactions;
    }

    public enum Purpose { PROFILE, IDENTIFICATION }
    public record FileSpec(long bytes, long originalBytes) {}
    public record IssueRequest(Purpose purpose, List<FileSpec> files) {}
    public record UploadTarget(int index, String uploadUrl, Map<String, List<String>> headers) {}
    public record IssueResponse(UUID uploadSessionId, Instant expiresAt, List<UploadTarget> files) {}
    public record Item(String key, long bytes, long originalBytes) {}
    public record Manifest(List<Item> files) {}
    public record StoredImage(String key, long bytes, long originalBytes, int width, int height) {}

    public IssueResponse issue(Integer userId, IssueRequest request) {
        if (request == null || request.purpose() == null || request.files() == null
                || request.files().isEmpty() || request.files().size() > 5
                || request.purpose() == Purpose.PROFILE && request.files().size() != 2) {
            throw invalid("업로드 사진 개수가 올바르지 않습니다.");
        }
        long limit = request.purpose() == Purpose.PROFILE ? 5L * 1024 * 1024 : 50L * 1024 * 1024;
        long total = 0;
        long originalTotal = 0;
        for (FileSpec file : request.files()) {
            if (file == null || file.bytes() <= 0 || file.bytes() > limit
                    || file.originalBytes() <= 0 || file.originalBytes() > limit) {
                throw invalid("사진 용량이 허용 범위를 벗어났습니다.");
            }
            total += file.bytes();
            originalTotal += file.originalBytes();
        }
        if (total > limit) throw invalid("사진 전체 용량이 허용 범위를 벗어났습니다.");
        if (request.purpose() == Purpose.IDENTIFICATION && originalTotal > limit) {
            throw invalid("원본 사진 전체 용량이 허용 범위를 벗어났습니다.");
        }
        UUID id = UUID.randomUUID();
        Instant expires = Instant.now().plusSeconds(300);
        List<Item> items = new ArrayList<>();
        List<UploadTarget> targets = new ArrayList<>();
        for (int i = 0; i < request.files().size(); i++) {
            FileSpec file = request.files().get(i);
            // Direct-upload objects are private and never used as verified image references.
            String key = properties.pathPrefix() + "/uploads/" + userId + "/" + id + "/" + i + ".jpg";
            var signed = presigner.presignPutObject(PutObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(5))
                    .putObjectRequest(PutObjectRequest.builder().bucket(properties.bucket()).key(key)
                            .contentType("image/jpeg").contentLength(file.bytes()).build()).build());
            if (!signed.signedHeaders().containsKey("content-length")) {
                throw new IllegalStateException("Upload length must be signed");
            }
            Map<String, List<String>> headers = new java.util.LinkedHashMap<>(signed.signedHeaders());
            headers.remove("host");
            targets.add(new UploadTarget(i, signed.url().toString(), Map.copyOf(headers)));
            items.add(new Item(key, file.bytes(), file.originalBytes()));
        }
        sessionRepository.create(id, userId, request.purpose().name(), json(new Manifest(items)),
                Instant.now().plusSeconds(600));
        return new IssueResponse(id, expires, List.copyOf(targets));
    }

    /** Claims only this session; different sessions remain concurrent. No network work holds a DB lock. */
    public <T> T consume(Integer userId, UUID id, Purpose purpose, Object request, Class<T> responseType,
                         Function<List<StoredImage>, T> action) {
        if (id == null) throw invalid("업로드 세션이 필요합니다.");
        String fingerprint = fingerprint(json(request));
        boolean claimed = sessionRepository.tryClaim(id, userId, purpose.name(), fingerprint, Instant.now());
        if (!claimed) {
            ImageUploadSession session = sessionRepository.findActiveOwned(id, userId, purpose.name(), Instant.now())
                    .orElseThrow(() -> invalid("업로드 세션이 만료되었거나 유효하지 않습니다."));
            if ("CONSUMED".equals(session.status()) && fingerprint.equals(session.fingerprint())) {
                return parse(session.response(), responseType);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리 중이거나 사용된 업로드 세션입니다.");
        }
        List<StoredImage> snapshots = new ArrayList<>();
        List<String> createdKeys = new ArrayList<>();
        try {
            String manifestJson = sessionRepository.findManifestById(id);
            Manifest manifest = parse(manifestJson, Manifest.class);
            for (int i = 0; i < manifest.files().size(); i++) {
                Item item = manifest.files().get(i);
                checkHead(item.key(), item.bytes());
                String snapshot = properties.pathPrefix() + "/pending/" + userId + "/" + UUID.randomUUID() + "/" + i + ".jpg";
                createdKeys.add(snapshot);
                copy(item.key(), snapshot, "pending");
                // Validate the immutable server-only copy, not the mutable presigned destination.
                checkHead(snapshot, item.bytes());
                JpegHeaderValidator.Dimensions dimensions;
                try (var stream = s3.getObject(GetObjectRequest.builder().bucket(properties.bucket()).key(snapshot)
                        .range("bytes=0-" + (JpegHeaderValidator.MAX_HEADER_BYTES - 1)).build());
                     var input = new BufferedInputStream(stream, 8192)) {
                    dimensions = JpegHeaderValidator.inspect(input);
                }
                int bound = purpose == Purpose.IDENTIFICATION ? 1600 : i == 0 ? 512 : 128;
                if (dimensions.width() > bound || dimensions.height() > bound
                        || purpose == Purpose.PROFILE && dimensions.width() != dimensions.height()) {
                    throw invalid("사진 해상도가 허용 범위를 벗어났습니다.");
                }
                snapshots.add(new StoredImage(snapshot, item.bytes(), item.originalBytes(), dimensions.width(), dimensions.height()));
                log.info("image_upload_diagnostic requestId={} stage=header-verified imageIndex={} fileBytes={} width={} height={}",
                        MDC.get("requestId"), i, item.bytes(), dimensions.width(), dimensions.height());
            }
            if (purpose == Purpose.PROFILE && snapshots.get(1).width() != Math.min(128, snapshots.get(0).width())) {
                throw invalid("프로필 썸네일 크기가 올바르지 않습니다.");
            }
            T result;
            if (purpose == Purpose.PROFILE) {
                // Persist the profile and replay receipt atomically. Claim/validation happen before this transaction.
                result = transactions.execute(status -> {
                    T response = action.apply(List.copyOf(snapshots));
                    sessionRepository.markConsumed(id, json(response));
                    return response;
                });
            } else {
                // Do not hold a database connection while waiting for the identification provider.
                result = action.apply(List.copyOf(snapshots));
                sessionRepository.markConsumed(id, json(result));
            }
            for (Item item : manifest.files()) deleteQuietly(item.key());
            if (purpose == Purpose.PROFILE) for (String key : createdKeys) deleteQuietly(key);
            return result;
        } catch (java.io.IOException exception) {
            release(id, createdKeys);
            throw invalid("사진 헤더를 확인할 수 없습니다.");
        } catch (NoSuchKeyException exception) {
            release(id, createdKeys);
            throw invalid("사진 업로드가 완료되지 않았습니다.");
        } catch (RuntimeException exception) {
            release(id, createdKeys);
            if (exception instanceof S3Exception s3Exception && s3Exception.statusCode() == 404) {
                throw invalid("사진 업로드가 완료되지 않았습니다.");
            }
            throw exception;
        }
    }

    private void release(UUID id, List<String> snapshots) {
        for (String key : snapshots) deleteQuietly(key);
        sessionRepository.releaseClaim(id);
    }

    private void checkHead(String key, long bytes) {
        var head = s3.headObject(HeadObjectRequest.builder().bucket(properties.bucket()).key(key).build());
        if (head.contentLength() != bytes || !"image/jpeg".equals(head.contentType())) {
            throw invalid("업로드 사진 용량 또는 형식이 일치하지 않습니다.");
        }
    }

    public void copy(String source, String target, String status) {
        s3.copyObject(CopyObjectRequest.builder().sourceBucket(properties.bucket()).sourceKey(source)
                .destinationBucket(properties.bucket()).destinationKey(target).contentType("image/jpeg")
                .metadataDirective(MetadataDirective.REPLACE).tagging("status=" + status)
                .taggingDirective(TaggingDirective.REPLACE).build());
    }

    public Resource resource(StoredImage image) {
        return new AbstractResource() {
            @Override public String getDescription() { return "Validated identification image"; }
            @Override public String getFilename() { return "plant.jpg"; }
            @Override public long contentLength() { return image.bytes(); }
            @Override public InputStream getInputStream() {
                var response = s3.getObject(GetObjectRequest.builder().bucket(properties.bucket()).key(image.key()).build());
                return new java.io.FilterInputStream(response) {
                    private boolean exhausted;
                    @Override public int read() throws java.io.IOException {
                        int value = response.read();
                        if (value < 0) exhausted = true;
                        return value;
                    }
                    @Override public int read(byte[] bytes, int offset, int length) throws java.io.IOException {
                        int count = response.read(bytes, offset, length);
                        if (count < 0) exhausted = true;
                        return count;
                    }
                    @Override public void close() throws java.io.IOException {
                        // On upstream failure, do not drain the remaining S3 body just to reuse its connection.
                        if (exhausted) response.close();
                        else response.abort();
                    }
                };
            }
        };
    }

    public void deleteQuietly(String key) {
        try { s3.deleteObject(DeleteObjectRequest.builder().bucket(properties.bucket()).key(key).build()); }
        catch (RuntimeException ignored) { /* S3 lifecycle removes private orphan uploads. */ }
    }

    @Scheduled(fixedDelay = 3600000)
    public void purgeExpiredSessions() {
        sessionRepository.deleteExpired(Instant.now());
    }

    private String json(Object value) {
        try { return mapper.writer().with(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(value); }
        catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Cannot serialize upload session", exception); }
    }
    private <T> T parse(String value, Class<T> type) {
        try { return mapper.readValue(value, type); }
        catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Cannot read upload session", exception); }
    }
    private String fingerprint(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }
    private ResponseStatusException invalid(String reason) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason); }
}
