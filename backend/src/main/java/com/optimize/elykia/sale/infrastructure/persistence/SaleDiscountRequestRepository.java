package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleDiscountRequest;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SaleDiscountRequestRepository extends JpaRepository<SaleDiscountRequest, Long> {
    List<SaleDiscountRequest> findByStatusOrderByIdDesc(SaleRequestStatus status);
    List<SaleDiscountRequest> findByStatusAndAgencyIdOrderByIdDesc(SaleRequestStatus status, Long agencyId);
    List<SaleDiscountRequest> findBySaleIdOrderByIdDesc(Long saleId);
    boolean existsBySaleIdAndStatus(Long saleId, SaleRequestStatus status);
    long countByStatusAndAgencyId(SaleRequestStatus status, Long agencyId);
}
