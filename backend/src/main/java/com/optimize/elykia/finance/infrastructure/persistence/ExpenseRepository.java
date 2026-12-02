package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.finance.domain.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface ExpenseRepository extends GenericRepository<Expense, Long> {

    @Query("SELECT SUM(e.amount) FROM Expense e WHERE e.expenseDate BETWEEN :startDate AND :endDate")
    BigDecimal getTotalAmountByPeriod(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);
    
    Page<Expense> findByAgencyId(Long agencyId, Pageable pageable);

    List<Expense> findByExpenseDateBetween(LocalDate startDate, LocalDate endDate);

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0) FROM Expense e JOIN e.expenseType t
            WHERE e.agencyId = :agencyId
              AND e.expenseDate BETWEEN :start AND :end
              AND e.status = com.optimize.elykia.finance.domain.ExpensePaymentStatus.PAID
              AND e.paidFromKind = 'GUICHET'
              AND e.remittanceId IS NULL
              AND t.countsAsAgencyCharge = true
            """)
    BigDecimal sumGuichetCharges(
            @Param("agencyId") Long agencyId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("""
            SELECT e FROM Expense e JOIN e.expenseType t
            WHERE e.agencyId = :agencyId
              AND e.expenseDate BETWEEN :start AND :end
              AND e.status = com.optimize.elykia.finance.domain.ExpensePaymentStatus.PAID
              AND e.paidFromKind = 'GUICHET'
              AND e.remittanceId IS NULL
              AND t.countsAsAgencyCharge = true
            """)
    List<Expense> findGuichetCharges(
            @Param("agencyId") Long agencyId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0) FROM Expense e
            WHERE e.agencyId = :agencyId
              AND e.expenseType.id = :typeId
              AND e.status = com.optimize.elykia.finance.domain.ExpensePaymentStatus.PAID
              AND e.expenseDate BETWEEN :start AND :end
            """)
    BigDecimal sumPaidForType(
            @Param("agencyId") Long agencyId, @Param("typeId") Long typeId,
            @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query("""
            select count(e) from Expense e
            where e.agencyId = :agencyId
              and e.status = com.optimize.elykia.finance.domain.ExpensePaymentStatus.PAID
              and e.expenseDate between :start and :end
              and e.receiptObjectKey is null
              and e.expenseType.attachmentRequiredAbove is not null
              and e.amount > e.expenseType.attachmentRequiredAbove
            """)
    long countMissingReceipt(
            @Param("agencyId") Long agencyId, @Param("start") LocalDate start, @Param("end") LocalDate end);
}
