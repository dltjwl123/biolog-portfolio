package com.biolog.biologserver.accountdeletion.service;

import com.biolog.biologserver.accountdeletion.dto.AccountDeletionRequest;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.service.EmailVerificationService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountDeletionRequestServiceTests {

    private static final String RECOVERY_EMAIL = "observer@example.com";
    private static final String NICKNAME = "초록관찰자";

    private EmailVerificationService emailVerificationService;
    private UserRepository userRepository;
    private UserDeletionService userDeletionService;
    private AccountDeletionRequestService service;

    @BeforeEach
    void setUp() {
        emailVerificationService = mock(EmailVerificationService.class);
        userRepository = mock(UserRepository.class);
        userDeletionService = mock(UserDeletionService.class);

        service = new AccountDeletionRequestService(
                emailVerificationService,
                userRepository,
                userDeletionService
        );
    }

    @Test
    void verifiesAndStartsDeletion() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(42);
        when(user.getPublicNickname()).thenReturn(NICKNAME);
        when(userRepository.findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                NICKNAME,
                RECOVERY_EMAIL
        ))
                .thenReturn(Optional.of(user));

        service.submit(new AccountDeletionRequest(
                NICKNAME,
                RECOVERY_EMAIL,
                "123456",
                true
        ));

        verify(emailVerificationService).confirmCode(
                RECOVERY_EMAIL,
                "123456",
                EmailVerificationPurpose.ACCOUNT_DELETION
        );
        verify(emailVerificationService).consumeVerified(
                RECOVERY_EMAIL,
                EmailVerificationPurpose.ACCOUNT_DELETION
        );

        verify(userDeletionService).requestDeletion(42, NICKNAME);
    }

    @Test
    void rejectsMismatchedNicknameAndRecoveryEmailWithoutRevealingWhichValueFailed() {
        when(userRepository.findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                NICKNAME,
                RECOVERY_EMAIL
        )).thenReturn(Optional.empty());

        var exception = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.submit(new AccountDeletionRequest(
                        NICKNAME,
                        RECOVERY_EMAIL,
                        "123456",
                        true
                ))
        );

        assertEquals("입력한 계정 정보를 확인해주세요.", exception.getReason());
    }
}
