package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleSyncDispute;
import com.optimize.elykia.sale.domain.SaleSyncDisputeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SaleSyncDisputeRepository extends JpaRepository<SaleSyncDispute, Long> {
    List<SaleSyncDispute> findByStatusOrderByIdDesc(SaleSyncDisputeStatus status);
    List<SaleSyncDispute> findByStatusAndAgencyIdOrderByIdDesc(SaleSyncDisputeStatus status, Long agencyId);
}
