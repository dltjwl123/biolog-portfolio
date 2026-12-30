package com.biolog.biologserver.user.repository;

import com.biolog.biologserver.user.domain.User;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {

    boolean existsByIdAndDeletedAtIsNull(Integer id);

    boolean existsByEmail(String email);

    boolean existsByRecoveryEmail(String recoveryEmail);

    boolean existsByNicknameAndRecoveryEmailAndDeletedAtIsNull(
            String nickname,
            String recoveryEmail
    );

    boolean existsByNickname(String nickname);

    Optional<User> findByEmailAndDeletedAtIsNull(String email);

    Optional<User> findByNicknameAndRecoveryEmailAndDeletedAtIsNull(
            String nickname,
            String recoveryEmail
    );

    Optional<User> findByIdAndDeletedAtIsNull(Integer id);
}
