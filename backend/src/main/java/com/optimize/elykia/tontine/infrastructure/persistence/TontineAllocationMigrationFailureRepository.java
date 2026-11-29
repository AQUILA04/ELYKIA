package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineAllocationMigrationFailure;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TontineAllocationMigrationFailureRepository
        extends JpaRepository<TontineAllocationMigrationFailure, Long> {

    Page<TontineAllocationMigrationFailure> findByRunIdOrderByIdAsc(Long runId, Pageable pageable);

    void deleteByRunIdAndMemberId(Long runId, Long memberId);
}
