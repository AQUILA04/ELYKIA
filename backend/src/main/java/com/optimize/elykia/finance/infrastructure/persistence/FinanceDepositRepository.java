package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDeposit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface FinanceDepositRepository extends JpaRepository<FinanceDeposit, Long> {

    Optional<FinanceDeposit> findByIdempotencyKey(String idempotencyKey);

    Optional<FinanceDeposit> findByAuthenticityCode(String authenticityCode);

    boolean existsByAuthenticityCode(String authenticityCode);

    Page<FinanceDeposit> findByAgencyIdAndBusinessDate(Long agencyId, LocalDate businessDate, Pageable pageable);

    Page<FinanceDeposit> findByAgencyId(Long agencyId, Pageable pageable);

    List<FinanceDeposit> findTop40ByAgencyIdAndCommercialUsernameOrderByBusinessDateDescIdDesc(
            Long agencyId, String commercialUsername);
}
