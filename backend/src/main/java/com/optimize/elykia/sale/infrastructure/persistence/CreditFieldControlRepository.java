package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.sale.domain.CreditFieldControl;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CreditFieldControlRepository extends GenericRepository<CreditFieldControl, Long> {
    Optional<CreditFieldControl> findFirstByCredit_idAndStateOrderByObservedAtDesc(Long creditId, State state);

    List<CreditFieldControl> findByCredit_idAndStateOrderByObservedAtDesc(Long creditId, State state);

    List<CreditFieldControl> findByCredit_IdInAndObservedAtBetweenAndState(
            List<Long> creditIds,
            LocalDateTime start,
            LocalDateTime end,
            State state
    );

    @Query("""
            SELECT c FROM CreditFieldControl c
            JOIN FETCH c.credit
            WHERE c.state = com.optimize.common.entities.enums.State.ENABLED
              AND c.credit.id IN :creditIds
              AND c.observedAt = (
                SELECT MAX(c2.observedAt) FROM CreditFieldControl c2
                WHERE c2.credit.id = c.credit.id
                  AND c2.state = com.optimize.common.entities.enums.State.ENABLED
              )
            """)
    List<CreditFieldControl> findLatestByCreditIds(@Param("creditIds") Collection<Long> creditIds);

    boolean existsByReference(String reference);

    Optional<CreditFieldControl> findByReference(String reference);

    @Query("""
            SELECT c FROM CreditFieldControl c
            JOIN FETCH c.credit cr
            LEFT JOIN FETCH cr.client
            WHERE c.state = com.optimize.common.entities.enums.State.ENABLED
              AND c.status = com.optimize.elykia.sale.domain.FieldControlStatus.ECART
              AND c.observedAt = (
                SELECT MAX(c2.observedAt) FROM CreditFieldControl c2
                WHERE c2.credit.id = c.credit.id
                  AND c2.state = com.optimize.common.entities.enums.State.ENABLED
              )
              AND LOWER(cr.collector) = LOWER(COALESCE(:commercial, cr.collector))
            """)
    List<CreditFieldControl> findLatestEcarts(@Param("commercial") String commercial);

    @Query(value = """
            SELECT COALESCE(SUM(c.notebook_total_amount), 0)
            FROM credit_field_control c
            JOIN credit cr ON cr.id = c.credit_id
            WHERE c.visibility = 'ENABLED'
              AND LOWER(cr.collector) = LOWER(:commercial)
              AND c.id = (
                SELECT c2.id FROM credit_field_control c2
                WHERE c2.credit_id = c.credit_id AND c2.visibility = 'ENABLED'
                ORDER BY c2.observed_at DESC, c2.id DESC
                LIMIT 1
              )
            """, nativeQuery = true)
    Double sumLatestNotebookForCollector(@Param("commercial") String commercial);

    @Query(value = """
            SELECT COALESCE(SUM(c.difference_amount), 0)
            FROM credit_field_control c
            JOIN credit cr ON cr.id = c.credit_id
            WHERE c.visibility = 'ENABLED'
              AND c.difference_amount > 0.5
              AND LOWER(cr.collector) = LOWER(:commercial)
              AND c.id = (
                SELECT c2.id FROM credit_field_control c2
                WHERE c2.credit_id = c.credit_id AND c2.visibility = 'ENABLED'
                ORDER BY c2.observed_at DESC, c2.id DESC
                LIMIT 1
              )
              AND NOT EXISTS (
                SELECT 1 FROM carnet_ecart_decision d
                WHERE d.credit_field_control_id = c.id
                  AND d.visibility = 'ENABLED'
                  AND d.status IN ('ACCEPTED', 'REJECTED')
              )
            """, nativeQuery = true)
    Double sumPendingPositiveDifferenceForCollector(@Param("commercial") String commercial);

    /**
     * Dernier contrôle de la période, limité aux crédits encore en cours.
     * Colonnes : dossiers, conformes, écarts.
     */
    @Query(value = """
            SELECT COUNT(*) AS dossiers,
                   COALESCE(SUM(CASE WHEN latest.status = 'CONFORME' THEN 1 ELSE 0 END), 0) AS conforme,
                   COALESCE(SUM(CASE WHEN latest.status = 'ECART' THEN 1 ELSE 0 END), 0) AS ecart
            FROM (
                SELECT DISTINCT ON (c.credit_id) c.status
                FROM credit_field_control c
                JOIN credit cr ON cr.id = c.credit_id
                WHERE c.visibility = 'ENABLED'
                  AND cr.visibility = 'ENABLED'
                  AND cr.status = 'INPROGRESS'
                  AND c.observed_at >= :startAt
                  AND c.observed_at < :endAt
                  AND (CAST(:observer AS text) IS NULL OR LOWER(c.observed_by) = LOWER(CAST(:observer AS text)))
                  AND (CAST(:commercial AS text) IS NULL OR LOWER(cr.collector) = LOWER(CAST(:commercial AS text)))
                ORDER BY c.credit_id, c.observed_at DESC, c.id DESC
            ) latest
            """, nativeQuery = true)
    List<Object[]> summarizeInProgressCoverage(
            @Param("observer") String observer,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt,
            @Param("commercial") String commercial);

    @Query(value = """
            SELECT COUNT(c.id)
            FROM credit_field_control c
            JOIN credit cr ON cr.id = c.credit_id
            WHERE c.visibility = 'ENABLED'
              AND c.observed_at >= :startAt
              AND c.observed_at < :endAt
              AND LOWER(c.observed_by) = LOWER(:observer)
              AND (CAST(:commercial AS text) IS NULL OR LOWER(cr.collector) = LOWER(CAST(:commercial AS text)))
            """, nativeQuery = true)
    long countEvents(
            @Param("observer") String observer,
            @Param("startAt") LocalDateTime startAt,
            @Param("endAt") LocalDateTime endAt,
            @Param("commercial") String commercial);
}
