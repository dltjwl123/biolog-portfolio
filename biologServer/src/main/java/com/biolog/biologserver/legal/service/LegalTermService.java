package com.biolog.biologserver.legal.service;

import com.biolog.biologserver.legal.domain.LegalTerm;
import com.biolog.biologserver.legal.domain.RegistrationSource;
import com.biolog.biologserver.legal.domain.UserTermAcceptance;
import com.biolog.biologserver.legal.dto.LegalTermResponse;
import com.biolog.biologserver.legal.repository.LegalTermRepository;
import com.biolog.biologserver.legal.repository.UserTermAcceptanceRepository;
import com.biolog.biologserver.user.domain.User;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class LegalTermService {
    private final LegalTermRepository legalTermRepository;
    private final UserTermAcceptanceRepository acceptanceRepository;

    public LegalTermService(
            LegalTermRepository legalTermRepository,
            UserTermAcceptanceRepository acceptanceRepository
    ) {
        this.legalTermRepository = legalTermRepository;
        this.acceptanceRepository = acceptanceRepository;
    }

    public List<LegalTermResponse> findActiveTerms() {
        return activeTerms().stream().map(LegalTermResponse::from).toList();
    }

    public void recordRequiredAcceptances(
            User user,
            List<Long> acceptedTermIds,
            RegistrationSource registrationSource
    ) {
        if (acceptedTermIds == null) {
            throw missingRequiredTerms();
        }
        Set<Long> requestedIds = new HashSet<>(acceptedTermIds);
        if (requestedIds.size() != acceptedTermIds.size()) {
            throw missingRequiredTerms();
        }
        List<LegalTerm> requiredTerms = activeTerms().stream()
                .filter(LegalTerm::isRequired)
                .toList();
        Set<Long> requiredIds = requiredTerms.stream()
                .map(LegalTerm::getId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (!requestedIds.equals(requiredIds)) {
            throw missingRequiredTerms();
        }
        Instant acceptedAt = Instant.now();
        acceptanceRepository.saveAll(requiredTerms.stream()
                .map(term -> new UserTermAcceptance(
                        user,
                        term,
                        registrationSource,
                        acceptedAt
                ))
                .toList());
    }

    private List<LegalTerm> activeTerms() {
        return legalTermRepository.findActive(Instant.now());
    }

    private ResponseStatusException missingRequiredTerms() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "현재 필수 약관에 모두 동의해야 가입할 수 있습니다."
        );
    }
}
