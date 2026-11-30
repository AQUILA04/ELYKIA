package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleSyncFailure;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleSyncFailureRepository extends JpaRepository<SaleSyncFailure, Long> {
    Page<SaleSyncFailure> findByAgencyIdOrderByOccurredAtDesc(Long agencyId, Pageable pageable);
    Page<SaleSyncFailure> findAllByOrderByOccurredAtDesc(Pageable pageable);
}
