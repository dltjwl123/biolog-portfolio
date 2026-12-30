package com.biolog.biologserver.legal.service;

import com.biolog.biologserver.legal.domain.LegalTerm;
import com.biolog.biologserver.legal.domain.RegistrationSource;
import com.biolog.biologserver.legal.repository.LegalTermRepository;
import com.biolog.biologserver.legal.repository.UserTermAcceptanceRepository;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class LegalTermServiceIntegrationTests {
    @Autowired
    private LegalTermService legalTermService;

    @Autowired
    private UserTermAcceptanceRepository acceptanceRepository;

    @Autowired
    private LegalTermRepository legalTermRepository;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void cleanUp() {
        acceptanceRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void recordsExactlyTheTwoRequiredTerms() {
        User user = userRepository.saveAndFlush(
                User.emailUser("terms@example.com", "hashed-password", "terms-user")
        );

        legalTermService.recordRequiredAcceptances(
                user,
                requiredTermIds(),
                RegistrationSource.EMAIL
        );

        assertEquals(2, acceptanceRepository.count());
    }

    @Test
    void rejectsRegistrationWhenARequiredTermIsMissing() {
        User user = userRepository.saveAndFlush(
                User.emailUser("missing@example.com", "hashed-password", "missing-user")
        );
        List<Long> requiredTermIds = requiredTermIds();
        List<Long> incompleteTermIds = requiredTermIds.subList(0, requiredTermIds.size() - 1);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> legalTermService.recordRequiredAcceptances(
                        user,
                        incompleteTermIds,
                        RegistrationSource.EMAIL
                )
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals(0, acceptanceRepository.count());
    }

    private List<Long> requiredTermIds() {
        return legalTermRepository.findActive(Instant.now()).stream()
                .filter(LegalTerm::isRequired)
                .map(LegalTerm::getId)
                .toList();
    }
}
