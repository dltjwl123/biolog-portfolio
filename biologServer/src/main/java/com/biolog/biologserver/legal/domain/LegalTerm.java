package com.biolog.biologserver.legal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(
        name = "legal_terms",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_legal_term_code_version",
                columnNames = {"code", "version"}
        )
)
public class LegalTerm {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 32)
    private String version;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(name = "public_url", nullable = false, length = 512)
    private String publicUrl;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(nullable = false)
    private boolean required;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "effective_at", nullable = false)
    private Instant effectiveAt;

    @Column(name = "retired_at")
    private Instant retiredAt;

    protected LegalTerm() {
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getVersion() { return version; }
    public String getTitle() { return title; }
    public String getPublicUrl() { return publicUrl; }
    public String getContentSha256() { return contentSha256; }
    public boolean isRequired() { return required; }
    public boolean isActive() { return active; }
    public Instant getEffectiveAt() { return effectiveAt; }
    public Instant getRetiredAt() { return retiredAt; }
}
