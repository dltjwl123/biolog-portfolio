package com.biolog.biologserver.user.repository;

import com.biolog.biologserver.user.domain.SocialAccountHistory;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SocialAccountHistoryRepository extends JpaRepository<SocialAccountHistory, Integer> {

    List<SocialAccountHistory> findAllByUserIdOrderByIdAsc(Integer userId);
}
