package com.biolog.biologserver.accountdeletion.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;

import java.util.List;
import java.util.UUID;
import java.util.Arrays;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Service
public class UserObjectStorageCleaner {
    private static final Logger LOG = LoggerFactory.getLogger(UserObjectStorageCleaner.class);
    private final S3Client s3Client;
    private final S3StorageProperties properties;

    public UserObjectStorageCleaner(S3Client s3Client, S3StorageProperties properties) {
        this.s3Client = s3Client;
        this.properties = properties;
    }

    public void deleteAllForUser(Integer userId) {
        deleteAllForUser(userId, UUID.randomUUID());
    }

    public void deleteAllForUser(Integer userId, UUID requestId) {
        deleteAllForUser(userId, requestId, 1);
    }

    public void deleteAllForUser(Integer userId, UUID requestId, int attempt) {
        LOG.info("account_cleanup_start requestId={}", requestId);
        deleteObjectPrefix(properties.pathPrefix() + "/pending/" + userId + "/", requestId, "ACCOUNT", attempt);
        deleteObjectPrefix(properties.pathPrefix() + "/observations/" + userId + "/", requestId, "ACCOUNT", attempt);
        deleteObjectPrefix(properties.pathPrefix() + "/profile_photos/" + userId + "/", requestId, "ACCOUNT", attempt);
        LOG.info("account_cleanup_complete requestId={}", requestId);
    }

    public void deleteObjectPrefix(String prefix, UUID requestId, String kind, int attempt) {
        boolean valid = List.of("pending/", "observations/", "profile_photos/").stream()
                .anyMatch(directory -> prefix.startsWith(properties.pathPrefix() + "/" + directory));
        if (!valid || !prefix.endsWith("/") || prefix.contains("..")) {
            throw new IllegalArgumentException("정리 대상 경로가 허용된 환경에 속하지 않습니다.");
        }
        String continuationToken = null;
        int deletedCount = 0;
        LOG.info("s3_cleanup_start requestId={} kind={} attempt={}", requestId, kind, attempt);
        do {
            ListObjectsV2Response response;
            try {
                response = s3Client.listObjectsV2(
                    ListObjectsV2Request.builder()
                            .bucket(properties.bucket())
                            .prefix(prefix)
                            .continuationToken(continuationToken)
                            .build()
            );
            } catch (RuntimeException failure) {
                logFailure(requestId, kind, "ListObjectsV2", attempt, failure);
                throw failure;
            }
            List<ObjectIdentifier> objects = response.contents().stream()
                    .map(item -> ObjectIdentifier.builder().key(item.key()).build())
                    .toList();
            if (!objects.isEmpty()) {
                DeleteObjectsResponse deletion;
                try {
                    deletion = s3Client.deleteObjects(DeleteObjectsRequest.builder()
                        .bucket(properties.bucket())
                        .delete(Delete.builder().objects(objects).quiet(true).build())
                        .build());
                } catch (RuntimeException failure) {
                    logFailure(requestId, kind, "DeleteObjects", attempt, failure);
                    throw failure;
                }
                if (!deletion.errors().isEmpty()) {
                    LOG.error("s3_cleanup_rejected requestId={} kind={} operation=DeleteObjects attempt={} "
                                    + "awsCode={} httpStatus={} awsRequestId={} failedCount={}",
                            requestId, kind, attempt,
                            deletion.errors().stream().map(error -> safeCode(error.code())).distinct().toList(),
                            deletion.sdkHttpResponse() == null ? null : deletion.sdkHttpResponse().statusCode(),
                            deletion.responseMetadata() == null ? null : safeCode(deletion.responseMetadata().requestId()),
                            deletion.errors().size());
                    IllegalStateException failure = new IllegalStateException("사용자 이미지 일부를 삭제하지 못했습니다.");
                    LOG.error("s3_cleanup_partial_failure requestId={} kind={} exceptionType={} stack={}",
                            requestId, kind, failure.getClass().getSimpleName(), Arrays.toString(failure.getStackTrace()));
                    throw failure;
                }
                deletedCount += objects.size();
            }
            continuationToken = response.nextContinuationToken();
        } while (continuationToken != null);
        LOG.info("s3_cleanup_complete requestId={} kind={} attempt={} deletedCount={}", requestId, kind, attempt, deletedCount);
    }

    private void logFailure(UUID id, String kind, String operation, int attempt, RuntimeException failure) {
        S3Exception s3 = failure instanceof S3Exception exception ? exception : null;
        LOG.error("s3_cleanup_failed requestId={} kind={} operation={} attempt={} awsCode={} "
                        + "httpStatus={} awsRequestId={} failedCount=1 exceptionType={} stack={}",
                id, kind, operation, attempt,
                s3 == null || s3.awsErrorDetails() == null ? null : safeCode(s3.awsErrorDetails().errorCode()),
                s3 == null ? null : s3.statusCode(), s3 == null ? null : safeCode(s3.requestId()),
                failure.getClass().getSimpleName(), Arrays.toString(failure.getStackTrace()));
    }

    private static String safeCode(String value) {
        return value == null ? null : value.replaceAll("[^A-Za-z0-9_-]", "");
    }
}
