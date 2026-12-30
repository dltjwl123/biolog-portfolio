package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DirectImageUploadTests {
    private S3Client s3;
    private DirectImageUploadService uploads;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setup() {
        s3 = mock(S3Client.class);
        jdbc = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
        jdbc.execute("CREATE TABLE image_upload_sessions(id uuid PRIMARY KEY,user_id integer,purpose varchar(20),manifest text,status varchar(16),expires_at timestamp with time zone,request_fingerprint varchar(64),response_json text)");
        S3Presigner signer = S3Presigner.builder().region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test-access", "test-secret"))).build();
        uploads = new DirectImageUploadService(s3, signer, new S3StorageProperties("test-bucket", "us-east-1", "test"),
                new com.biolog.biologserver.storage.repository.ImageUploadSessionRepository(jdbc), new ObjectMapper(),
                new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource())));
    }

    @Test
    void signsExactLengthAndJpegTypeWithoutHostHeader() {
        var session = issue();
        var target = session.files().getFirst();
        assertThat(target.headers()).containsEntry("content-length", List.of("100"));
        assertThat(target.headers()).containsEntry("content-type", List.of("image/jpeg"));
        assertThat(target.headers()).doesNotContainKey("host");
        assertThat(target.uploadUrl()).contains("X-Amz-Expires=300");
        assertThat(target.headers()).doesNotContainKeys("x-amz-checksum-crc32", "authorization");
    }

    @Test
    void validatesServerSnapshotAndReplaysSameResultWithoutProcessingAgain() {
        var session = issue();
        validObject(1600, 1200);
        AtomicInteger calls = new AtomicInteger();
        String result = uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.IDENTIFICATION,
                "request", String.class, images -> {
                    calls.incrementAndGet();
                    assertThat(images.getFirst().key()).contains("/pending/");
                    assertThat(images.getFirst().width()).isEqualTo(1600);
                    return "success";
                });
        assertThat(result).isEqualTo("success");
        assertThat(uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.IDENTIFICATION,
                "request", String.class, ignored -> { throw new AssertionError("reprocessed"); })).isEqualTo("success");
        assertThat(calls).hasValue(1);
        var requests = org.mockito.ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3).getObject(requests.capture());
        assertThat(requests.getValue().key()).contains("/pending/");
        assertThat(requests.getValue().range()).isEqualTo("bytes=0-65535");
        assertThatThrownBy(() -> uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.IDENTIFICATION,
                "other-request", String.class, ignored -> "wrong")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void rejectsWrongOwnerPurposeAndExpiredSessionsBeforeS3Access() {
        var session = issue();
        assertThatThrownBy(() -> consume(8, session.uploadSessionId())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.PROFILE,
                "request", String.class, ignored -> "wrong")).isInstanceOf(ResponseStatusException.class);
        jdbc.update("UPDATE image_upload_sessions SET expires_at=CURRENT_TIMESTAMP - INTERVAL '1' HOUR");
        assertThatThrownBy(() -> consume(7, session.uploadSessionId())).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(s3);
    }

    @Test
    void rejectsSizeMismatchBeforeCopying() {
        var session = issue();
        when(s3.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().contentLength(101L).contentType("image/jpeg").build());
        assertThatThrownBy(() -> consume(7, session.uploadSessionId())).isInstanceOf(ResponseStatusException.class);
        verify(s3, never()).copyObject(any(CopyObjectRequest.class));
    }

    @Test
    void rejectsOversizeDimensionsAndDeletesRejectedSnapshot() {
        var session = issue();
        validObject(65535, 65535);
        assertThatThrownBy(() -> consume(7, session.uploadSessionId())).isInstanceOf(ResponseStatusException.class);
        verify(s3).deleteObject(any(DeleteObjectRequest.class));
        assertThat(jdbc.queryForObject("SELECT status FROM image_upload_sessions", String.class)).isEqualTo("ISSUED");
    }

    @Test
    void malformedAndExcessiveHeadersAreRejectedWithinFixedReadBudget() throws Exception {
        assertThat(JpegHeaderValidator.inspect(new ByteArrayInputStream(jpeg(512, 512))))
                .isEqualTo(new JpegHeaderValidator.Dimensions(512, 512));
        assertThatThrownBy(() -> JpegHeaderValidator.inspect(new ByteArrayInputStream("<html>".getBytes(java.nio.charset.StandardCharsets.US_ASCII))))
                .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> JpegHeaderValidator.inspect(new ByteArrayInputStream(new byte[]{(byte) 255, (byte) 216})))
                .isInstanceOf(IOException.class);
        ByteArrayOutputStream excessive = new ByteArrayOutputStream();
        excessive.write(new byte[]{(byte) 255, (byte) 216, (byte) 255, (byte) 225, (byte) 255, (byte) 255});
        excessive.write(new byte[65533]);
        assertThatThrownBy(() -> JpegHeaderValidator.inspect(new ByteArrayInputStream(excessive.toByteArray())))
                .isInstanceOf(IOException.class);
    }

    @Test
    void profileBusinessWriteRollsBackAndSnapshotsAreRemovedWhenSaveFails() {
        jdbc.execute("CREATE TABLE test_profile_updates(id integer)");
        var session = uploads.issue(7, new DirectImageUploadService.IssueRequest(DirectImageUploadService.Purpose.PROFILE,
                List.of(new DirectImageUploadService.FileSpec(100, 200), new DirectImageUploadService.FileSpec(100, 200))));
        when(s3.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().contentLength(100L).contentType("image/jpeg").build());
        when(s3.getObject(any(GetObjectRequest.class))).thenReturn(
                new ResponseInputStream<>(GetObjectResponse.builder().build(), new ByteArrayInputStream(jpeg(512, 512))))
                .thenReturn(
                new ResponseInputStream<>(GetObjectResponse.builder().build(), new ByteArrayInputStream(jpeg(128, 128))));
        assertThatThrownBy(() -> uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.PROFILE,
                "request", String.class, images -> {
                    jdbc.update("INSERT INTO test_profile_updates VALUES(1)");
                    throw new IllegalStateException("Database save failure");
                })).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM test_profile_updates", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM image_upload_sessions", String.class)).isEqualTo("ISSUED");
        verify(s3, times(2)).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void processingSessionDoesNotAllowDuplicateWork() {
        var session = issue();
        jdbc.update("UPDATE image_upload_sessions SET status='PROCESSING'");
        assertThatThrownBy(() -> consume(7, session.uploadSessionId()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(409));
        verifyNoInteractions(s3);
    }

    @Test
    void requestFingerprintIsIndependentOfMapEntryOrder() {
        var session = issue();
        validObject(800, 600);
        var first = new java.util.LinkedHashMap<String, Object>();
        first.put("capturedAt", 123L);
        first.put("organs", List.of("AUTO"));
        var second = new java.util.LinkedHashMap<String, Object>();
        second.put("organs", List.of("AUTO"));
        second.put("capturedAt", 123L);
        uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.IDENTIFICATION,
                first, String.class, ignored -> "success");
        assertThat(uploads.consume(7, session.uploadSessionId(), DirectImageUploadService.Purpose.IDENTIFICATION,
                second, String.class, ignored -> { throw new AssertionError("reprocessed"); })).isEqualTo("success");
    }

    @Test
    void diagnosticLogsLinkRequestWithoutObjectKeysOrPresignedUrls() {
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(DirectImageUploadService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        org.slf4j.MDC.put("requestId", "diagnostic-request");
        try {
            var session = issue();
            validObject(800, 600);
            consume(7, session.uploadSessionId());
            assertThat(appender.list).hasSize(1);
            assertThat(appender.list.getFirst().getFormattedMessage())
                    .contains("requestId=diagnostic-request", "stage=header-verified", "fileBytes=100", "width=800", "height=600")
                    .doesNotContain("/pending/", "/uploads/", "test-bucket", "uploadUrl", "Authorization", "userId");
        } finally {
            org.slf4j.MDC.remove("requestId");
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    private DirectImageUploadService.IssueResponse issue() {
        return uploads.issue(7, new DirectImageUploadService.IssueRequest(DirectImageUploadService.Purpose.IDENTIFICATION,
                List.of(new DirectImageUploadService.FileSpec(100, 200))));
    }

    @Test
    void rejectsInvalidCountsEmptyFilesAndExcessiveCombinedSizeBeforeSigning() {
        var empty = new DirectImageUploadService.FileSpec(0, 1);
        var large = new DirectImageUploadService.FileSpec(30L * 1024 * 1024, 30L * 1024 * 1024);
        assertThatThrownBy(() -> uploads.issue(7, new DirectImageUploadService.IssueRequest(
                DirectImageUploadService.Purpose.IDENTIFICATION, List.of()))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> uploads.issue(7, new DirectImageUploadService.IssueRequest(
                DirectImageUploadService.Purpose.IDENTIFICATION, List.of(empty)))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> uploads.issue(7, new DirectImageUploadService.IssueRequest(
                DirectImageUploadService.Purpose.IDENTIFICATION, List.of(large, large)))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> uploads.issue(7, new DirectImageUploadService.IssueRequest(
                DirectImageUploadService.Purpose.PROFILE, List.of(new DirectImageUploadService.FileSpec(100, 200)))))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM image_upload_sessions", Integer.class)).isZero();
        verifyNoInteractions(s3);
    }
    private String consume(int userId, UUID sessionId) {
        return uploads.consume(userId, sessionId, DirectImageUploadService.Purpose.IDENTIFICATION, "request", String.class, ignored -> "success");
    }
    private void validObject(int width, int height) {
        when(s3.headObject(any(HeadObjectRequest.class))).thenReturn(HeadObjectResponse.builder().contentLength(100L).contentType("image/jpeg").build());
        when(s3.getObject(any(GetObjectRequest.class))).thenAnswer(ignored -> new ResponseInputStream<>(GetObjectResponse.builder().build(),
                new ByteArrayInputStream(jpeg(width, height))));
    }
    static byte[] jpeg(int width, int height) {
        return new byte[]{(byte) 255,(byte) 216,(byte) 255,(byte) 192,0,17,8,(byte)(height >> 8),(byte)height,
                (byte)(width >> 8),(byte)width,3,1,17,0,2,17,0,3,17,0,(byte)255,(byte)218,0,12,3,1,0,2,17,3,17,0,63,0};
    }
}
