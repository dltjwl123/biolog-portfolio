package com.biolog.biologserver.auth.kakao.service;

import com.biolog.biologserver.auth.kakao.domain.KakaoIdentity;
import com.biolog.biologserver.auth.kakao.domain.KakaoLoginTicket;
import com.biolog.biologserver.auth.kakao.repository.KakaoLoginTicketRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class KakaoLoginTicketServiceIntegrationTests {

    @Autowired
    private KakaoLoginTicketService ticketService;

    @Autowired
    private KakaoLoginTicketRepository ticketRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        ticketRepository.deleteAll();
    }

    @Test
    void issuesHashedTicketAndConsumesItOnlyOnce() {
        String ticket = ticketService.issue(new KakaoIdentity("kakao-subject"));

        assertThat(ticket).matches("[A-Za-z0-9_-]{43}");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from kakao_login_ticket where token_hash = ?",
                Integer.class,
                ticket
        )).isZero();
        assertThat(ticketService.consume(ticket).subject()).isEqualTo("kakao-subject");

        ResponseStatusException reused = assertThrows(
                ResponseStatusException.class,
                () -> ticketService.consume(ticket)
        );
        assertThat(reused.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsUnknownTicket() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> ticketService.consume("unknown-ticket")
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsExpiredTicket() throws NoSuchAlgorithmException {
        String ticket = "expired-ticket";
        String tokenHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(ticket.getBytes(StandardCharsets.UTF_8))
        );
        ticketRepository.save(new KakaoLoginTicket(
                tokenHash,
                "expired-kakao-subject",
                LocalDateTime.now().minusSeconds(1)
        ));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> ticketService.consume(ticket)
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
