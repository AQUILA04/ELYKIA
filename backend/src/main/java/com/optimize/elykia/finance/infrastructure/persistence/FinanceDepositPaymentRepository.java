package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDepositPayment;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.domain.FinancePaymentMode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface FinanceDepositPaymentRepository extends JpaRepository<FinanceDepositPayment, Long> {

    @Query("""
            select coalesce(sum(p.amount), 0) from FinanceDepositPayment p
            where p.deposit.agencyId = :agencyId
              and p.deposit.status = :status
              and p.mode = :mode
              and p.deposit.businessDate between :start and :end
            """)
    BigDecimal sumByAgencyAndStatusAndModeBetween(
            @Param("agencyId") Long agencyId,
            @Param("status") FinanceDepositStatus status,
            @Param("mode") FinancePaymentMode mode,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);
}
