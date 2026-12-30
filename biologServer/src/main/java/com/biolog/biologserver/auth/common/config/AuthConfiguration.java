package com.biolog.biologserver.auth.common.config;

import com.biolog.biologserver.auth.email.verification.config.EmailVerificationProperties;
import com.biolog.biologserver.auth.email.passwordreset.config.PasswordResetProperties;
import com.biolog.biologserver.auth.google.config.GoogleAuthProperties;
import com.biolog.biologserver.auth.apple.config.AppleAuthProperties;
import com.biolog.biologserver.auth.apple.config.AppleTokenProperties;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@EnableAsync
@EnableConfigurationProperties({
        AuthProperties.class,
        EmailVerificationProperties.class,
        PasswordResetProperties.class,
        GoogleAuthProperties.class,
        AppleAuthProperties.class, AppleTokenProperties.class
})
public class AuthConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    ObjectMapper objectMapper() {
        return new ObjectMapper();
    }
}
