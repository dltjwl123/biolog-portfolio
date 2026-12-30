package com.biolog.biologserver.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "social_account_history")
public class SocialAccountHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer provider;

    @Column(name = "provider_id", nullable = false)
    private String providerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false, length = 16)
    private String status;

    protected SocialAccountHistory() {
    }

    private SocialAccountHistory(
            SocialAccount socialAccount,
            SocialAccountHistoryStatus status
    ) {
        this.provider = socialAccount.getProvider();
        this.providerId = socialAccount.getProviderId();
        this.user = socialAccount.getUser();
        this.status = status.getValue();
    }

    public static SocialAccountHistory connected(SocialAccount socialAccount) {
        return new SocialAccountHistory(socialAccount, SocialAccountHistoryStatus.CONNECTED);
    }

    public static SocialAccountHistory deactivated(SocialAccount socialAccount) {
        return new SocialAccountHistory(socialAccount, SocialAccountHistoryStatus.DEACTIVATED);
    }

    public Integer getProvider() {
        return provider;
    }

    public String getProviderId() {
        return providerId;
    }

    public User getUser() {
        return user;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getStatus() {
        return status;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
