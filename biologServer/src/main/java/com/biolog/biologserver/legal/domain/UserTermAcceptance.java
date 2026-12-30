package com.biolog.biologserver.legal.domain;

import com.biolog.biologserver.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(
        name = "user_term_acceptances",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_term_acceptance",
                columnNames = {"user_id", "term_id"}
        )
)
public class UserTermAcceptance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "term_id", nullable = false)
    private LegalTerm term;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", nullable = false, length = 16)
    private RegistrationSource registrationSource;

    protected UserTermAcceptance() {
    }

    public UserTermAcceptance(
            User user,
            LegalTerm term,
            RegistrationSource registrationSource,
            Instant acceptedAt
    ) {
        this.user = user;
        this.term = term;
        this.registrationSource = registrationSource;
        this.acceptedAt = acceptedAt;
    }
}
