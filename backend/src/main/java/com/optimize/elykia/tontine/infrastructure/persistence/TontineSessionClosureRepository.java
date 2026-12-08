package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineSessionClosure;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TontineSessionClosureRepository extends JpaRepository<TontineSessionClosure, Long> {
    List<TontineSessionClosure> findByTontineSessionIdOrderByPerformedAtDesc(Long tontineSessionId);

    Optional<TontineSessionClosure> findFirstByTontineSessionIdOrderByPerformedAtDesc(Long tontineSessionId);

    Page<TontineSessionClosure> findByAgencyIdOrderByPerformedAtDesc(Long agencyId, Pageable pageable);
}
