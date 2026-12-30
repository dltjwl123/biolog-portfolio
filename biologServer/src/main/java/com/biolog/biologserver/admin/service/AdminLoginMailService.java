package com.biolog.biologserver.admin.service;

import com.biolog.biologserver.auth.email.verification.config.EmailVerificationProperties;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AdminLoginMailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailVerificationProperties emailProperties;

    public AdminLoginMailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            EmailVerificationProperties emailProperties
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.emailProperties = emailProperties;
    }

    @Async
    public void sendCode(String recipient, String code) {
        send(recipient, "초록담 관리자 로그인 인증번호", "관리자 로그인 인증번호는 " + code + "입니다.\n3분 안에 입력해주세요. 본인이 요청하지 않았다면 무시해주세요.");
    }

    private void send(String recipient, String subject, String text) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(emailProperties.sender())) {
            return;
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(formatSender());
        if (StringUtils.hasText(emailProperties.replyTo())) {
            message.setReplyTo(emailProperties.replyTo());
        }
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (MailException ignored) {
            // 요청 응답에서 계정 존재 여부나 메일 발송 상태를 노출하지 않습니다.
        }
    }

    private String formatSender() {
        if (!StringUtils.hasText(emailProperties.senderName())) {
            return emailProperties.sender();
        }
        return emailProperties.senderName() + " <" + emailProperties.sender() + ">";
    }
}
