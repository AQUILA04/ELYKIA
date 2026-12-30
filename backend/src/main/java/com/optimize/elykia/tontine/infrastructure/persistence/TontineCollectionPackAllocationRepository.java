package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineCollectionPackAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TontineCollectionPackAllocationRepository
        extends JpaRepository<TontineCollectionPackAllocation, Long> {
}
