package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.TreasuryMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

public interface TreasuryMovementRepository extends JpaRepository<TreasuryMovement, Long> {

    boolean existsBySourceTypeAndSourceId(String sourceType, String sourceId);

    Page<TreasuryMovement> findByAgencyId(Long agencyId, Pageable pageable);

    @Query("select coalesce(sum(m.amount), 0) from TreasuryMovement m where m.toAccountId = :accountId")
    BigDecimal sumIncoming(@Param("accountId") Long accountId);

    @Query("select coalesce(sum(m.amount), 0) from TreasuryMovement m where m.fromAccountId = :accountId")
    BigDecimal sumOutgoing(@Param("accountId") Long accountId);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.toAccountId = :accountId and m.businessDate <= :date
            """)
    BigDecimal sumIncomingUntil(@Param("accountId") Long accountId, @Param("date") java.time.LocalDate date);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.fromAccountId = :accountId and m.businessDate <= :date
            """)
    BigDecimal sumOutgoingUntil(@Param("accountId") Long accountId, @Param("date") java.time.LocalDate date);

    @Query("""
            select distinct m.businessDate from TreasuryMovement m
            where m.agencyId = :agencyId and m.businessDate between :start and :end
            """)
    java.util.List<java.time.LocalDate> activeDates(
            @Param("agencyId") Long agencyId,
            @Param("start") java.time.LocalDate start,
            @Param("end") java.time.LocalDate end);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.toAccountId = :accountId and m.businessDate < :date
            """)
    BigDecimal sumIncomingBefore(@Param("accountId") Long accountId, @Param("date") java.time.LocalDate date);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.fromAccountId = :accountId and m.businessDate < :date
            """)
    BigDecimal sumOutgoingBefore(@Param("accountId") Long accountId, @Param("date") java.time.LocalDate date);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.toAccountId = :accountId and m.businessDate between :start and :end
            """)
    BigDecimal sumIncomingBetween(
            @Param("accountId") Long accountId,
            @Param("start") java.time.LocalDate start,
            @Param("end") java.time.LocalDate end);

    @Query("""
            select coalesce(sum(m.amount), 0) from TreasuryMovement m
            where m.fromAccountId = :accountId and m.businessDate between :start and :end
            """)
    BigDecimal sumOutgoingBetween(
            @Param("accountId") Long accountId,
            @Param("start") java.time.LocalDate start,
            @Param("end") java.time.LocalDate end);
}
