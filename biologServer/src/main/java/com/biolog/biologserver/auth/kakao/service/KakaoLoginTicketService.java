package com.biolog.biologserver.auth.kakao.service;

import com.biolog.biologserver.auth.kakao.config.KakaoAuthProperties;
import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.domain.KakaoLoginTicket;
import com.biolog.biologserver.auth.kakao.repository.KakaoLoginTicketRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class KakaoLoginTicketService {

    private static final int TICKET_BYTE_LENGTH = 32;

    private final KakaoAuthProperties properties;
    private final KakaoLoginTicketRepository ticketRepository;
    private final SecureRandom secureRandom;

    public KakaoLoginTicketService(
            KakaoAuthProperties properties,
            KakaoLoginTicketRepository ticketRepository
    ) {
        this.properties = properties;
        this.ticketRepository = ticketRepository;
        this.secureRandom = new SecureRandom();
    }

    @Transactional
    public String issue(KakaoIdentity identity) {
        byte[] bytes = new byte[TICKET_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        LocalDateTime expiresAt = LocalDateTime.now()
                .plusSeconds(properties.loginTicketExpirationSeconds());

        ticketRepository.save(new KakaoLoginTicket(hash(ticket), identity.subject(), expiresAt));
        return ticket;
    }

    @Transactional
    public KakaoIdentity consume(String ticket) {
        KakaoLoginTicket loginTicket = ticketRepository.findForUpdateByTokenHash(hash(ticket))
                .orElseThrow(this::invalidTicket);
        LocalDateTime now = LocalDateTime.now();
        if (loginTicket.isConsumed() || loginTicket.isExpired(now)) {
            throw invalidTicket();
        }

        loginTicket.consume(now);
        return new KakaoIdentity(loginTicket.getKakaoSubject());
    }

    private String hash(String ticket) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(ticket.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private ResponseStatusException invalidTicket() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "유효하지 않거나 만료된 카카오 로그인 티켓입니다."
        );
    }
}
