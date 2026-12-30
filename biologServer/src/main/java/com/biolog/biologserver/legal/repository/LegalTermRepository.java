package com.biolog.biologserver.legal.repository;

import com.biolog.biologserver.legal.domain.LegalTerm;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface LegalTermRepository extends JpaRepository<LegalTerm, Long> {
    @Query("""
            select term
            from LegalTerm term
            where term.active = true
              and term.effectiveAt <= :now
              and (term.retiredAt is null or term.retiredAt > :now)
            order by term.id asc
            """)
    List<LegalTerm> findActive(@Param("now") Instant now);
}
