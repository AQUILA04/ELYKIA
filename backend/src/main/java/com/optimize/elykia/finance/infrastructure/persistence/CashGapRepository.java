package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CashGapStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CashGapRepository extends JpaRepository<CashGap, Long> {

    Optional<CashGap> findByAgencyIdAndCommercialUsernameAndBusinessDate(
            Long agencyId, String commercialUsername, LocalDate businessDate);

    Page<CashGap> findByAgencyId(Long agencyId, Pageable pageable);

    List<CashGap> findByAgencyIdAndStatusNot(Long agencyId, CashGapStatus status);

    List<CashGap> findByBusinessDateBetweenAndStatusNot(LocalDate start, LocalDate end, CashGapStatus status);

    List<CashGap> findByAgencyIdAndBusinessDateBetweenAndStatusNot(
            Long agencyId, LocalDate start, LocalDate end, CashGapStatus status);

    List<CashGap> findByBusinessDateBetweenAndStatus(LocalDate start, LocalDate end, CashGapStatus status);

    List<CashGap> findByAgencyIdAndBusinessDateBetweenAndStatus(
            Long agencyId, LocalDate start, LocalDate end, CashGapStatus status);

    long countByAgencyIdAndStatusAndBusinessDateBetween(
            Long agencyId, CashGapStatus status, LocalDate start, LocalDate end);

    long countByAgencyIdAndStatus(Long agencyId, CashGapStatus status);

    long countByAgencyIdAndStatusAndBusinessDateBefore(Long agencyId, CashGapStatus status, LocalDate date);

    List<CashGap> findByAgencyIdAndCommercialUsernameOrderByBusinessDateDesc(Long agencyId, String commercialUsername);

    @Query("""
            select coalesce(sum(g.amount - g.coveredAmount), 0) from CashGap g
            where g.agencyId = :agencyId and g.status = :status
            """)
    BigDecimal sumRemaining(@Param("agencyId") Long agencyId, @Param("status") CashGapStatus status);
}
