package com.biolog.biologserver.auth.kakao.repository;

import com.biolog.biologserver.auth.kakao.domain.KakaoLoginTicket;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface KakaoLoginTicketRepository extends JpaRepository<KakaoLoginTicket, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ticket from KakaoLoginTicket ticket where ticket.tokenHash = :tokenHash")
    Optional<KakaoLoginTicket> findForUpdateByTokenHash(@Param("tokenHash") String tokenHash);
}
