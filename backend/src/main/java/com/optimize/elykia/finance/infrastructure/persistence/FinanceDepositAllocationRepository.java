package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.FinanceDepositAllocation;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface FinanceDepositAllocationRepository extends JpaRepository<FinanceDepositAllocation, Long> {

    @Query("""
            select allocation.category, coalesce(sum(allocation.amount), 0)
            from FinanceDepositAllocation allocation
            where allocation.commercialUsername = :username
              and allocation.businessDate = :businessDate
              and allocation.deposit.status = :status
            group by allocation.category
            """)
    List<Object[]> sumByCategory(
            @Param("username") String username,
            @Param("businessDate") LocalDate businessDate,
            @Param("status") FinanceDepositStatus status);

    @Query("""
            select coalesce(sum(allocation.amount), 0)
            from FinanceDepositAllocation allocation
            where allocation.commercialUsername = :username
              and allocation.businessDate = :businessDate
              and allocation.deposit.status = :status
            """)
    BigDecimal sumAmount(
            @Param("username") String username,
            @Param("businessDate") LocalDate businessDate,
            @Param("status") FinanceDepositStatus status);
}
