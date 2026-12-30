package com.biolog.biologserver.storage.service;

import com.biolog.biologserver.storage.config.S3StorageProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.support.AllEncompassingFormHttpMessageConverter;
import org.springframework.util.LinkedMultiValueMap;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class StoredImageStreamingTests {
    @Test
    void eightConcurrentMultipartRequestsStream512MiBWith128MiBHeap() throws Exception {
        long length = 64L * 1024 * 1024;
        AtomicLong delivered = new AtomicLong();
        S3Client s3 = mock(S3Client.class);
        when(s3.getObject(any(GetObjectRequest.class))).thenAnswer(ignored -> new ResponseInputStream<>(
                GetObjectResponse.builder().contentLength(length).build(), new InputStream() {
                    private long remaining = length;
                    @Override public int read() {
                        if (remaining == 0) return -1;
                        remaining--;
                        delivered.incrementAndGet();
                        return 0;
                    }
                    @Override public int read(byte[] bytes, int offset, int count) {
                        if (remaining == 0) return -1;
                        int actual = (int) Math.min(count, remaining);
                        Arrays.fill(bytes, offset, offset + actual, (byte) 0);
                        remaining -= actual;
                        delivered.addAndGet(actual);
                        return actual;
                    }
                }));
        DirectImageUploadService uploads = new DirectImageUploadService(s3, null,
                new S3StorageProperties("test", "us-east-1", "test"), null, new ObjectMapper(), null);
        var resource = uploads.resource(new DirectImageUploadService.StoredImage("private.jpg", length, length, 1600, 1200));
        assertThat(resource.contentLength()).isEqualTo(length);
        verifyNoInteractions(s3);
        try (var executor = Executors.newFixedThreadPool(8)) {
            var tasks = java.util.stream.IntStream.range(0, 8).mapToObj(index -> executor.submit(() -> {
                var body = new LinkedMultiValueMap<String, Object>();
                body.add("images", resource);
                var converter = new AllEncompassingFormHttpMessageConverter();
                converter.write(body, MediaType.MULTIPART_FORM_DATA, new HttpOutputMessage() {
                    private final HttpHeaders headers = new HttpHeaders();
                    @Override public HttpHeaders getHeaders() { return headers; }
                    @Override public OutputStream getBody() { return OutputStream.nullOutputStream(); }
                });
                return true;
            })).toList();
            for (var task : tasks) assertThat(task.get()).isTrue();
        }
        assertThat(delivered.get()).isEqualTo(length * 8);
        verify(s3, times(8)).getObject(any(GetObjectRequest.class));
    }
}
