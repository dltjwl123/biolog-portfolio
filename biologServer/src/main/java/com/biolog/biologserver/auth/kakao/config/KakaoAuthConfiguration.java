package com.biolog.biologserver.auth.kakao.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(KakaoAuthProperties.class)
public class KakaoAuthConfiguration {

    @Bean("kakaoOAuthRestClient")
    RestClient kakaoOAuthRestClient(KakaoAuthProperties properties) {
        return createRestClient(properties.tokenUrl());
    }

    @Bean("kakaoApiRestClient")
    RestClient kakaoApiRestClient(KakaoAuthProperties properties) {
        return createRestClient(properties.userInfoUrl());
    }

    private RestClient createRestClient(String baseUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
