package com.biolog.biologserver.accountdeletion.service;

import com.biolog.biologserver.accountdeletion.dto.AccountDeletionRequest;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.dto.EmailVerificationResponse;
import com.biolog.biologserver.auth.email.verification.service.EmailVerificationService;
import com.biolog.biologserver.user.domain.User;
import com.biolog.biologserver.user.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class AccountDeletionRequestService {

    private final EmailVerificationService emailVerificationService;
    private final UserRepository userRepository;
    private final UserDeletionService userDeletionService;

    public AccountDeletionRequestService(
            EmailVerificationService emailVerificationService,
            UserRepository userRepository,
            UserDeletionService userDeletionService
    ) {
        this.emailVerificationService = emailVerificationService;
        this.userRepository = userRepository;
        this.userDeletionService = userDeletionService;
    }

    public EmailVerificationResponse sendVerificationCode(
            String rawNickname,
            String rawRecoveryEmail
    ) {
        return emailVerificationService.sendAccountDeletionCode(
                rawNickname,
                rawRecoveryEmail
        );
    }

    public void submit(AccountDeletionRequest request) {
        String recoveryEmail = normalizeEmail(request.recoveryEmail());
        String nickname = normalizeNickname(request.nickname());
        emailVerificationService.confirmCode(
                recoveryEmail,
                request.verificationCode(),
                EmailVerificationPurpose.ACCOUNT_DELETION
        );

        User user = userRepository.findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                        nickname,
                        recoveryEmail
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "입력한 계정 정보를 확인해주세요."
                ));

        emailVerificationService.consumeVerified(
                recoveryEmail,
                EmailVerificationPurpose.ACCOUNT_DELETION
        );
        userDeletionService.requestDeletion(user.getId(), user.getPublicNickname());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeNickname(String nickname) {
        return nickname.trim();
    }
}
