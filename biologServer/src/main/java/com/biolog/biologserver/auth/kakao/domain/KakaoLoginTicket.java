package com.biolog.biologserver.auth.kakao.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "kakao_login_ticket")
public class KakaoLoginTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "kakao_subject", nullable = false)
    private String kakaoSubject;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "consumed_at")
    private LocalDateTime consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected KakaoLoginTicket() {
    }

    public KakaoLoginTicket(String tokenHash, String kakaoSubject, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash;
        this.kakaoSubject = kakaoSubject;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired(LocalDateTime now) {
        return !expiresAt.isAfter(now);
    }

    public boolean isConsumed() {
        return consumedAt != null;
    }

    public void consume(LocalDateTime now) {
        consumedAt = now;
    }

    public String getKakaoSubject() {
        return kakaoSubject;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
