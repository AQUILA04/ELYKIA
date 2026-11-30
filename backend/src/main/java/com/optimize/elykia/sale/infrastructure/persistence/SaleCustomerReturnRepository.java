package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.SaleCustomerReturn;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SaleCustomerReturnRepository extends JpaRepository<SaleCustomerReturn, Long> {
    List<SaleCustomerReturn> findByStatusOrderByIdDesc(SaleRequestStatus status);
    List<SaleCustomerReturn> findByStatusAndAgencyIdOrderByIdDesc(SaleRequestStatus status, Long agencyId);
    List<SaleCustomerReturn> findBySaleIdOrderByIdDesc(Long saleId);
    boolean existsBySaleIdAndStatus(Long saleId, SaleRequestStatus status);
    long countByStatusAndAgencyId(SaleRequestStatus status, Long agencyId);
}
