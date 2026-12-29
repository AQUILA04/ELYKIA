package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.DebtDocument;
import com.optimize.elykia.sale.domain.DebtPeriodGrain;
import com.optimize.elykia.sale.domain.DebtStatus;
import com.optimize.elykia.sale.domain.DebtType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DebtDocumentRepository extends JpaRepository<DebtDocument, Long> {

    boolean existsByReference(String reference);

    @Query("""
            SELECT d FROM DebtDocument d
            LEFT JOIN FETCH d.lines
            WHERE d.id = :id
            """)
    Optional<DebtDocument> findByIdWithLines(@Param("id") Long id);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType = :type
              AND d.periodGrain = :grain
              AND d.periodYear = :year
              AND (:month IS NULL OR d.periodMonth = :month)
              AND (:day IS NULL OR d.periodDay = :day)
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
            """)
    Optional<DebtDocument> findActiveByPeriod(
            @Param("holder") String holder,
            @Param("type") DebtType type,
            @Param("grain") DebtPeriodGrain grain,
            @Param("year") Integer year,
            @Param("month") Integer month,
            @Param("day") LocalDate day);

    Optional<DebtDocument> findByMonthlyStockIdAndDebtTypeAndStatusNot(
            Long monthlyStockId, DebtType debtType, DebtStatus status);

    /** Dettes d'une liste de stocks mensuels (vue équipe, une requête). */
    List<DebtDocument> findByMonthlyStockIdInAndDebtTypeAndStatusNot(
            Collection<Long> monthlyStockIds, DebtType debtType, DebtStatus status);

    Optional<DebtDocument> findByInventoryIdAndDebtTypeAndStatusNot(
            Long inventoryId, DebtType debtType, DebtStatus status);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE (:holder IS NULL OR d.holderUsername = :holder)
              AND (:type IS NULL OR d.debtType = :type)
              AND (:status IS NULL OR d.status = :status)
              AND (:year IS NULL OR d.periodYear = :year)
              AND (:month IS NULL OR d.periodMonth = :month)
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
            ORDER BY d.periodYear DESC, d.periodMonth DESC NULLS LAST, d.periodDay DESC NULLS LAST, d.id DESC
            """)
    Page<DebtDocument> search(
            @Param("holder") String holder,
            @Param("type") DebtType type,
            @Param("status") DebtStatus status,
            @Param("year") Integer year,
            @Param("month") Integer month,
            Pageable pageable);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType = :type
              AND d.status IN :statuses
            ORDER BY d.periodYear ASC, d.periodMonth ASC NULLS LAST, d.periodDay ASC NULLS LAST, d.id ASC
            """)
    List<DebtDocument> findOpenByHolderAndType(
            @Param("holder") String holder,
            @Param("type") DebtType type,
            @Param("statuses") Collection<DebtStatus> statuses);

    @Query("""
            SELECT COALESCE(SUM(d.grossAmount), 0), COALESCE(SUM(d.paidAmount + d.offsetAmount), 0)
            FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType = com.optimize.elykia.sale.domain.DebtType.MERCHANDISE
              AND d.periodYear = :year
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
            """)
    List<Object[]> sumMerchandiseYearlyTotals(
            @Param("holder") String holder,
            @Param("year") int year);

    @Query("""
            SELECT COALESCE(SUM(d.remainingAmount), 0)
            FROM DebtDocument d
            WHERE d.debtType <> com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS
              AND d.status IN (
                com.optimize.elykia.sale.domain.DebtStatus.OPEN,
                com.optimize.elykia.sale.domain.DebtStatus.PARTIALLY_SETTLED)
            """)
    double sumOpenDebtRemaining();

    /** Même total, limité aux dettes dont le titulaire du compte est rattaché à l'agence. */
    @Query(nativeQuery = true, value = """
            SELECT COALESCE(SUM(d.remaining_amount), 0) FROM debt_document d
            WHERE d.debt_type <> 'CASH_SURPLUS'
              AND d.status IN ('OPEN', 'PARTIALLY_SETTLED')
              AND EXISTS (SELECT 1 FROM uacc u
                          WHERE u.accuser = d.holder_username AND u.current_agency_id = :agencyId)
            """)
    double sumOpenDebtRemainingByAgency(@org.springframework.data.repository.query.Param("agencyId") Long agencyId);

    @Query("""
            SELECT COALESCE(SUM(d.remainingAmount), 0)
            FROM DebtDocument d
            WHERE d.debtType = com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS
              AND d.status IN (
                com.optimize.elykia.sale.domain.DebtStatus.OPEN,
                com.optimize.elykia.sale.domain.DebtStatus.PARTIALLY_SETTLED)
            """)
    double sumOpenSurplusRemaining();

    @Query("""
            SELECT d.debtType, COALESCE(SUM(d.remainingAmount), 0)
            FROM DebtDocument d
            WHERE d.status IN (
                com.optimize.elykia.sale.domain.DebtStatus.OPEN,
                com.optimize.elykia.sale.domain.DebtStatus.PARTIALLY_SETTLED)
            GROUP BY d.debtType
            """)
    List<Object[]> sumRemainingByType();

    @Query("""
            SELECT COUNT(d) > 0 FROM DebtDocument d
            WHERE d.monthlyStock.id = :stockId
              AND d.debtType = com.optimize.elykia.sale.domain.DebtType.MERCHANDISE
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
            """)
    boolean existsActiveMerchandiseForStock(@Param("stockId") Long stockId);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType IN (
                com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE,
                com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS)
              AND d.periodGrain = com.optimize.elykia.sale.domain.DebtPeriodGrain.MONTH
              AND d.periodYear = :year
              AND d.periodMonth = :month
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
              AND (d.debtOrigin IS NULL OR d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.CASH_CONSTITUTION)
            """)
    Optional<DebtDocument> findActiveCashMonth(
            @Param("holder") String holder,
            @Param("year") int year,
            @Param("month") int month);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType IN (
                com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE,
                com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS)
              AND d.periodGrain = com.optimize.elykia.sale.domain.DebtPeriodGrain.DAY
              AND d.periodDay = :day
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
              AND (d.debtOrigin IS NULL OR d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.CASH_CONSTITUTION)
            """)
    Optional<DebtDocument> findActiveCashDay(
            @Param("holder") String holder,
            @Param("day") LocalDate day);

    @Query("""
            SELECT d.periodDay FROM DebtDocument d
            WHERE d.holderUsername = :holder
              AND d.debtType IN (
                com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE,
                com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS)
              AND d.periodGrain = com.optimize.elykia.sale.domain.DebtPeriodGrain.DAY
              AND d.periodYear = :year
              AND d.periodMonth = :month
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
              AND (d.debtOrigin IS NULL OR d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.CASH_CONSTITUTION)
            """)
    List<LocalDate> findActiveCashDaysInMonth(
            @Param("holder") String holder,
            @Param("year") int year,
            @Param("month") int month);

    @Query("""
            SELECT d.periodDay FROM DebtDocument d
            WHERE UPPER(d.holderUsername) = UPPER(:holder)
              AND d.debtType IN (
                com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE,
                com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS)
              AND d.periodGrain = com.optimize.elykia.sale.domain.DebtPeriodGrain.DAY
              AND d.periodDay IS NOT NULL
              AND d.periodDay <= :end
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
              AND (d.debtOrigin IS NULL OR d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.CASH_CONSTITUTION)
            """)
    List<LocalDate> findActiveCashDaysUpTo(
            @Param("holder") String holder,
            @Param("end") LocalDate end);

    @Query("""
            SELECT d.holderUsername, d.periodDay FROM DebtDocument d
            WHERE UPPER(d.holderUsername) IN :holders
              AND d.debtType IN (
                com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE,
                com.optimize.elykia.sale.domain.DebtType.CASH_SURPLUS)
              AND d.periodGrain = com.optimize.elykia.sale.domain.DebtPeriodGrain.DAY
              AND d.periodDay IS NOT NULL
              AND d.periodDay < :before
              AND d.status <> com.optimize.elykia.sale.domain.DebtStatus.CANCELLED
              AND (d.debtOrigin IS NULL OR d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.CASH_CONSTITUTION)
            """)
    List<Object[]> findActiveCashDaysBefore(
            @Param("holders") Collection<String> holders,
            @Param("before") LocalDate before);

    @Query("""
            SELECT d FROM DebtDocument d
            WHERE LOWER(d.holderUsername) = LOWER(:holder)
              AND d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.FIELD_CONTROL
              AND d.debtType = com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE
              AND d.periodDay = :day
              AND d.cashCategory = :category
              AND d.status IN (
                com.optimize.elykia.sale.domain.DebtStatus.OPEN,
                com.optimize.elykia.sale.domain.DebtStatus.PARTIALLY_SETTLED)
            ORDER BY d.id ASC
            """)
    List<DebtDocument> findOpenFieldControlShortages(
            @Param("holder") String holder,
            @Param("day") LocalDate day,
            @Param("category") String category);

    @Query("""
            SELECT d.periodDay, COALESCE(SUM(d.remainingAmount), 0)
            FROM DebtDocument d
            WHERE LOWER(d.holderUsername) = LOWER(:holder)
              AND d.debtOrigin = com.optimize.elykia.sale.domain.DebtOrigin.FIELD_CONTROL
              AND d.debtType = com.optimize.elykia.sale.domain.DebtType.CASH_SHORTAGE
              AND d.periodDay BETWEEN :start AND :end
              AND d.status IN (
                com.optimize.elykia.sale.domain.DebtStatus.OPEN,
                com.optimize.elykia.sale.domain.DebtStatus.PARTIALLY_SETTLED)
            GROUP BY d.periodDay
            """)
    List<Object[]> sumOpenFieldControlRemainingByDay(
            @Param("holder") String holder,
            @Param("start") LocalDate start,
            @Param("end") LocalDate end);
}
