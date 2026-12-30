package com.biolog.biologserver.user.repository;

import com.biolog.biologserver.user.domain.SocialAccount;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SocialAccountRepository extends JpaRepository<SocialAccount, Integer> {

    boolean existsByProviderAndProviderId(Integer provider, String providerId);

    Optional<SocialAccount> findByProviderAndProviderId(Integer provider, String providerId);
}
