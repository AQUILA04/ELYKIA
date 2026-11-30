package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleCancelRequest;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SaleCancelRequestRepository extends JpaRepository<SaleCancelRequest, Long> {
    List<SaleCancelRequest> findByStatusOrderByIdDesc(SaleRequestStatus status);
    List<SaleCancelRequest> findByStatusAndAgencyIdOrderByIdDesc(SaleRequestStatus status, Long agencyId);
    List<SaleCancelRequest> findBySaleIdOrderByIdDesc(Long saleId);
    boolean existsBySaleIdAndStatus(Long saleId, SaleRequestStatus status);
    long countByStatusAndAgencyId(SaleRequestStatus status, Long agencyId);
}
