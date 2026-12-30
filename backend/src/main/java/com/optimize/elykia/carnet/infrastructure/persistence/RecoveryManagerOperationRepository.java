package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryManagerOperation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RecoveryManagerOperationRepository extends GenericRepository<RecoveryManagerOperation, Long> {

    @Query("SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END FROM RecoveryManagerOperation r " +
            "WHERE r.creditId = :creditId AND r.operationDate = :operationDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE")
    boolean existsByCreditIdAndOperationDate(@Param("creditId") Long creditId,
                                             @Param("operationDate") LocalDate operationDate);

    boolean existsByReference(String reference);

    Optional<RecoveryManagerOperation> findByReference(String reference);

    Optional<RecoveryManagerOperation> findByAuthenticityCode(String authenticityCode);

    boolean existsByAuthenticityCode(String authenticityCode);

    List<RecoveryManagerOperation> findByRemittanceId(Long remittanceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RecoveryManagerOperation r WHERE r.id = :id")
    Optional<RecoveryManagerOperation> lockById(@Param("id") Long id);

    @Query("SELECT r FROM RecoveryManagerOperation r " +
            "WHERE r.recoveryManagerUsername = :recoveryManagerUsername " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND r.remittanceId IS NULL " +
            "AND r.agencyId = :agencyId " +
            "ORDER BY r.operationDate ASC, r.id ASC")
    List<RecoveryManagerOperation> findPendingForRemittance(
            @Param("agencyId") Long agencyId,
            @Param("recoveryManagerUsername") String recoveryManagerUsername);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RecoveryManagerOperation r " +
            "WHERE r.recoveryManagerUsername = :recoveryManagerUsername " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND r.remittanceId IS NULL " +
            "AND r.agencyId = :agencyId " +
            "ORDER BY r.operationDate ASC, r.id ASC")
    List<RecoveryManagerOperation> lockPendingForRemittance(
            @Param("agencyId") Long agencyId,
            @Param("recoveryManagerUsername") String recoveryManagerUsername);

    @Query("SELECT r FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId)")
    Page<RecoveryManagerOperation> findByFilters(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId,
            Pageable pageable);

    @Query("SELECT r.commercialUsername, COUNT(r), SUM(r.amountCollected) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "GROUP BY r.commercialUsername")
    List<Object[]> findRemittanceByCommercial(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    @Query("SELECT COUNT(DISTINCT r.commercialUsername) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId)")
    Integer countDistinctCommercials(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    @Query("SELECT COALESCE(SUM(r.amountCollected), 0) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId)")
    Double sumAmountCollected(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    @Query("SELECT COUNT(r) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId)")
    Integer countOperations(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    @Query("SELECT COUNT(r) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND r.isPartial = :partial " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId)")
    Integer countOperationsByPartial(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("partial") boolean partial,
            @Param("agencyId") Long agencyId);

    /** Recouvré par jour : date, nombre d'opérations, montant. Board de recouvrement (tendance). */
    @Query("SELECT r.operationDate, COUNT(r), COALESCE(SUM(r.amountCollected), 0) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:recoveryManagerUsername IS NULL OR r.recoveryManagerUsername = :recoveryManagerUsername) " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "GROUP BY r.operationDate")
    List<Object[]> sumByDay(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("recoveryManagerUsername") String recoveryManagerUsername,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    /** Par chef : nom, nombre d'opérations, montant. Board de recouvrement (vue équipe). */
    @Query("SELECT r.recoveryManagerUsername, COUNT(r), COALESCE(SUM(r.amountCollected), 0) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate BETWEEN :startDate AND :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:commercialUsername IS NULL OR r.commercialUsername = :commercialUsername) " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "GROUP BY r.recoveryManagerUsername")
    List<Object[]> summarizeByRecoveryManager(
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("commercialUsername") String commercialUsername,
            @Param("agencyId") Long agencyId);

    /** Dernière date d'opération de chaque chef, jusqu'à la date donnée incluse. */
    @Query("SELECT r.recoveryManagerUsername, MAX(r.operationDate) FROM RecoveryManagerOperation r " +
            "WHERE r.operationDate <= :endDate " +
            "AND r.status = com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus.ACTIVE " +
            "AND (:agencyId IS NULL OR r.agencyId = :agencyId) " +
            "GROUP BY r.recoveryManagerUsername")
    List<Object[]> findLastOperationDateByRecoveryManager(
            @Param("endDate") LocalDate endDate,
            @Param("agencyId") Long agencyId);
}
