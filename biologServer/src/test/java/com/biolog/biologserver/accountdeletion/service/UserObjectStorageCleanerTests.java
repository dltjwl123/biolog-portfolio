package com.biolog.biologserver.accountdeletion.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.Level;
import ch.qos.logback.core.read.ListAppender;
import ch.qos.logback.classic.spi.ILoggingEvent;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserObjectStorageCleanerTests {
    private final S3Client s3 = mock(S3Client.class);
    private final UserObjectStorageCleaner cleaner = new UserObjectStorageCleaner(s3,
            new S3StorageProperties("test-bucket", "us-east-1", "production"));
    @Test void rejectsForeignEnvironmentBeforeAnyS3Request() {
        assertThrows(IllegalArgumentException.class, () -> cleaner.deleteObjectPrefix(
                "development/observations/1/", UUID.randomUUID(), "CONTENT", 1));
        verifyNoInteractions(s3);
    }
    @Test void logsAccessDeniedAsErrorWithoutPrintingSensitiveMessage() {
        Logger logger = (Logger) LoggerFactory.getLogger(UserObjectStorageCleaner.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>(); appender.start(); logger.addAppender(appender);
        try {
            when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenThrow(S3Exception.builder()
                    .statusCode(403).requestId("aws-request").message("secret-token-do-not-print")
                    .awsErrorDetails(AwsErrorDetails.builder().errorCode("AccessDenied").build()).build());
            UUID id = UUID.randomUUID();
            assertThrows(S3Exception.class, () -> cleaner.deleteObjectPrefix(
                    "production/observations/1/", id, "CONTENT", 2));
            String message = appender.list.getLast().getFormattedMessage();
            assertEquals(Level.ERROR, appender.list.getLast().getLevel());
            assertTrue(message.contains("AccessDenied"));
            assertTrue(message.contains(id.toString()));
            assertTrue(message.contains("httpStatus=403"));
            assertTrue(message.contains("attempt=2"));
            assertFalse(message.contains("secret-token"));
            assertNull(appender.list.getLast().getThrowableProxy());
        } finally { logger.detachAppender(appender); appender.stop(); }
    }
    @Test void batchErrorsAreNotReportedAsSuccess() {
        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(ListObjectsV2Response.builder()
                .contents(S3Object.builder().key("production/observations/1/a.jpg").build()).build());
        when(s3.deleteObjects(any(DeleteObjectsRequest.class))).thenReturn(DeleteObjectsResponse.builder()
                .errors(S3Error.builder().code("AccessDenied").message("secret-value").build()).build());
        assertThrows(IllegalStateException.class, () -> cleaner.deleteObjectPrefix(
                "production/observations/1/", UUID.randomUUID(), "CONTENT", 1));
    }
    @Test void deletesEveryPageAndPropagatesDeleteRejection() {
        when(s3.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(
                ListObjectsV2Response.builder().contents(S3Object.builder().key("a").build()).nextContinuationToken("next").build(),
                ListObjectsV2Response.builder().contents(S3Object.builder().key("b").build()).build());
        when(s3.deleteObjects(any(DeleteObjectsRequest.class))).thenReturn(DeleteObjectsResponse.builder().build());
        cleaner.deleteObjectPrefix("production/observations/1/", UUID.randomUUID(), "CONTENT", 1);
        verify(s3, times(2)).deleteObjects(any(DeleteObjectsRequest.class));
        when(s3.deleteObjects(any(DeleteObjectsRequest.class))).thenThrow(S3Exception.builder().statusCode(403).build());
        assertThrows(S3Exception.class, () -> cleaner.deleteObjectPrefix(
                "production/observations/1/", UUID.randomUUID(), "CONTENT", 2));
    }
}
