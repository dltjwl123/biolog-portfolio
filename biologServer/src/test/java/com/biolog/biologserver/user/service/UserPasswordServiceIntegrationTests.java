package com.biolog.biologserver.user.service;

import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class UserPasswordServiceIntegrationTests {

    @Autowired
    private UserPasswordService userPasswordService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    @Test
    void changesEmailUserPasswordAfterVerifyingCurrentPassword() {
        String previousHash = passwordEncoder.encode("password123");
        User user = userRepository.saveAndFlush(User.emailUser(
                "observer@example.com",
                previousHash,
                "observer"
        ));

        userPasswordService.changePassword(user.getId(), "password123", "next-password");

        String changedHash = userRepository.findById(user.getId()).orElseThrow().getPassword();
        assertNotEquals(previousHash, changedHash);
        assertTrue(passwordEncoder.matches("next-password", changedHash));
    }

    @Test
    void rejectsIncorrectCurrentPasswordWithoutChangingPassword() {
        String previousHash = passwordEncoder.encode("password123");
        User user = userRepository.saveAndFlush(User.emailUser(
                "observer@example.com",
                previousHash,
                "observer"
        ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userPasswordService.changePassword(
                        user.getId(),
                        "wrong-password",
                        "next-password"
                )
        );

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        assertEquals(
                previousHash,
                userRepository.findById(user.getId()).orElseThrow().getPassword()
        );
    }

    @Test
    void rejectsSocialUser() {
        User user = userRepository.saveAndFlush(User.socialUser("observer", "observer@example.com"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userPasswordService.changePassword(
                        user.getId(),
                        "password123",
                        "next-password"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }

    @Test
    void rejectsReusingCurrentPassword() {
        User user = userRepository.saveAndFlush(User.emailUser(
                "observer@example.com",
                passwordEncoder.encode("password123"),
                "observer"
        ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> userPasswordService.changePassword(
                        user.getId(),
                        "password123",
                        "password123"
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
