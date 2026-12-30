package com.biolog.biologserver.auth.apple.service;

import com.biolog.biologserver.auth.apple.domain.AppleLoginChallenge;
import com.biolog.biologserver.auth.apple.repository.AppleLoginChallengeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.UUID;

@Service
public class AppleLoginChallengeService {
    private final AppleLoginChallengeRepository challenges;

    public AppleLoginChallengeService(AppleLoginChallengeRepository challenges) {
        this.challenges = challenges;
    }

    @Transactional
    public String create() {
        Instant now = Instant.now();
        challenges.deleteExpired(now);
        String nonce = UUID.randomUUID().toString();
        challenges.save(new AppleLoginChallenge(nonce, now.plusSeconds(300)));
        return nonce;
    }

    @Transactional
    public void consume(String nonce) {
        if (nonce == null || challenges.consume(nonce, Instant.now()) != 1) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Apple 인증 요청이 만료되었거나 이미 사용되었습니다. 다시 로그인해주세요.");
        }
    }
}
