package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.RecoveryPromise;
import com.optimize.elykia.sale.domain.RecoveryPromiseStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecoveryPromiseRepository extends JpaRepository<RecoveryPromise, Long> {
    List<RecoveryPromise> findBySaleIdOrderByIdDesc(Long saleId);
    long countByStatus(RecoveryPromiseStatus status);
    long countByStatusAndAgencyId(RecoveryPromiseStatus status, Long agencyId);
}
