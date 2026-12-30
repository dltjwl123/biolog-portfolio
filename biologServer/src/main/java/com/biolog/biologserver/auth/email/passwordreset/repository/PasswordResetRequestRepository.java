package com.biolog.biologserver.auth.email.passwordreset.repository;

import com.biolog.biologserver.auth.email.passwordreset.domain.PasswordResetRequest;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface PasswordResetRequestRepository
        extends JpaRepository<PasswordResetRequest, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetRequest> findFirstByEmailOrderByIdDesc(String email);

    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetRequest> findById(Integer id);

    List<PasswordResetRequest> findAllByEmailAndUsedAtIsNull(String email);
}
