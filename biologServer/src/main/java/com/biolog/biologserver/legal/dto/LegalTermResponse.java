package com.biolog.biologserver.legal.dto;

import com.biolog.biologserver.legal.domain.LegalTerm;

import java.time.Instant;

public record LegalTermResponse(
        long id,
        String code,
        String version,
        String title,
        String publicUrl,
        String contentSha256,
        boolean required,
        Instant effectiveAt
) {
    public static LegalTermResponse from(LegalTerm term) {
        return new LegalTermResponse(
                term.getId(),
                term.getCode(),
                term.getVersion(),
                term.getTitle(),
                term.getPublicUrl(),
                term.getContentSha256(),
                term.isRequired(),
                term.getEffectiveAt()
        );
    }
}
