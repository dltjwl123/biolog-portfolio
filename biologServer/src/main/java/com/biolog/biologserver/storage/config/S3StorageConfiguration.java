package com.biolog.biologserver.storage.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;

import org.springframework.context.annotation.Bean;

import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
@EnableConfigurationProperties({S3StorageProperties.class, CdnStorageProperties.class})
public class S3StorageConfiguration {
    @Bean
    software.amazon.awssdk.services.s3.presigner.S3Presigner s3Presigner(S3StorageProperties properties) {
        return software.amazon.awssdk.services.s3.presigner.S3Presigner.builder()
                .region(Region.of(properties.region())).build();
    }
    @Bean
    S3Client s3Client(S3StorageProperties properties) {
        return S3Client.builder().region(Region.of(properties.region())).build();
    }
}
