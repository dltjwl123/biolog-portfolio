package com.biolog.biologserver.auth.email.verification.service;

import com.biolog.biologserver.auth.email.passwordreset.service.PasswordResetMailService;
import com.biolog.biologserver.auth.email.verification.config.EmailVerificationProperties;
import com.biolog.biologserver.auth.email.verification.domain.EmailVerificationPurpose;
import com.biolog.biologserver.auth.email.verification.repository.EmailVerificationRepository;
import com.biolog.biologserver.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransactionalMailMessageTests {

    private static final String SENDER = "noreply@example.org";
    private static final String SENDER_NAME = "초록담";
    private static final String REPLY_TO = "support@example.org";
    private static final String RECIPIENT = "observer@example.com";
    private static final String NICKNAME = "초록관찰자";

    private ObjectProvider<JavaMailSender> mailSenderProvider;
    private JavaMailSender mailSender;
    private EmailVerificationProperties properties;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        mailSenderProvider = mock(ObjectProvider.class);
        mailSender = mock(JavaMailSender.class);
        properties = new EmailVerificationProperties(180, SENDER, SENDER_NAME, REPLY_TO);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
    }

    @Test
    void administratorLoginReusesTheConfiguredSenderWithoutSendingAPassword() {
        var service = new com.biolog.biologserver.admin.service.AdminLoginMailService(mailSenderProvider, properties);
        service.sendCode(RECIPIENT, "123456");
        SimpleMailMessage message = captureSentMessage();
        assertEquals("초록담 <noreply@example.org>", message.getFrom());
        assertEquals(REPLY_TO, message.getReplyTo());
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
        assertEquals("초록담 관리자 로그인 인증번호", message.getSubject());
        org.junit.jupiter.api.Assertions.assertTrue(message.getText().contains("123456"));
    }

    @Test
    void verificationMailUsesChorokdamBrandAndSupportReplyAddress() {
        EmailVerificationRepository verificationRepository = mock(EmailVerificationRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(userRepository.existsByEmail(RECIPIENT)).thenReturn(false);
        when(verificationRepository.findByEmail(RECIPIENT)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("code-hash");

        EmailVerificationService service = new EmailVerificationService(
                verificationRepository,
                userRepository,
                passwordEncoder,
                mailSenderProvider,
                properties
        );

        service.sendCode(RECIPIENT);

        SimpleMailMessage message = captureSentMessage();
        assertEquals("초록담 <noreply@example.org>", message.getFrom());
        assertEquals(REPLY_TO, message.getReplyTo());
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
        assertEquals("초록담 이메일 인증 코드", message.getSubject());
    }

    @Test
    void recoveryEmailRegistrationAllowsAnAddressUsedByAnotherAccount() {
        EmailVerificationRepository verificationRepository = mock(EmailVerificationRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(userRepository.existsByEmail(RECIPIENT)).thenReturn(true);
        when(verificationRepository.findByEmail(RECIPIENT)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("code-hash");

        EmailVerificationService service = new EmailVerificationService(
                verificationRepository,
                userRepository,
                passwordEncoder,
                mailSenderProvider,
                properties
        );

        service.sendCode(
                RECIPIENT,
                EmailVerificationPurpose.RECOVERY_EMAIL_REGISTRATION
        );

        SimpleMailMessage message = captureSentMessage();
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
    }

    @Test
    void accountDeletionVerificationUsesTheRegisteredRecoveryEmail() {
        EmailVerificationRepository verificationRepository = mock(EmailVerificationRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(userRepository.existsByNicknameAndRecoveryEmailAndDeletedAtIsNull(
                NICKNAME,
                RECIPIENT
        )).thenReturn(true);
        when(verificationRepository.findByEmail(RECIPIENT)).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("code-hash");

        EmailVerificationService service = new EmailVerificationService(
                verificationRepository,
                userRepository,
                passwordEncoder,
                mailSenderProvider,
                properties
        );

        service.sendAccountDeletionCode(NICKNAME, RECIPIENT);

        SimpleMailMessage message = captureSentMessage();
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
        assertEquals("초록담 탈퇴 요청 인증 코드", message.getSubject());
    }

    @Test
    void accountDeletionVerificationDoesNotRevealUnknownRecoveryEmail() {
        EmailVerificationService service = new EmailVerificationService(
                mock(EmailVerificationRepository.class),
                mock(UserRepository.class),
                mock(PasswordEncoder.class),
                mailSenderProvider,
                properties
        );

        assertEquals(
                properties.expirationSeconds(),
                service.sendAccountDeletionCode(NICKNAME, RECIPIENT).expiresInSeconds()
        );

        verify(mailSender, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
    }

    @Test
    void passwordResetMailUsesChorokdamBrandAndSupportReplyAddress() {
        PasswordResetMailService service = new PasswordResetMailService(
                mailSenderProvider,
                properties
        );

        service.sendResetCode(RECIPIENT, "123456");

        SimpleMailMessage message = captureSentMessage();
        assertEquals("초록담 <noreply@example.org>", message.getFrom());
        assertEquals(REPLY_TO, message.getReplyTo());
        assertArrayEquals(new String[]{RECIPIENT}, message.getTo());
        assertEquals("초록담 비밀번호 재설정 코드", message.getSubject());
    }

    private SimpleMailMessage captureSentMessage() {
        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }
}
