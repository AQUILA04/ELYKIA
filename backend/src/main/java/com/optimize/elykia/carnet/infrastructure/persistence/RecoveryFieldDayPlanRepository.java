package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.carnet.domain.RecoveryFieldDayPlan;
import com.optimize.elykia.carnet.domain.FieldDayPlanStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RecoveryFieldDayPlanRepository extends GenericRepository<RecoveryFieldDayPlan, Long> {

    Optional<RecoveryFieldDayPlan> findByRecoveryManagerUsernameAndPlanDateAndStatus(
            String recoveryManagerUsername,
            LocalDate planDate,
            FieldDayPlanStatus status
    );

    Optional<RecoveryFieldDayPlan> findByIdAndRecoveryManagerUsername(Long id, String recoveryManagerUsername);

    List<RecoveryFieldDayPlan> findByPlanDate(LocalDate planDate);

    @org.springframework.data.jpa.repository.Query("SELECT p FROM RecoveryFieldDayPlan p " +
            "WHERE (:agencyId IS NULL OR p.agencyId = :agencyId) " +
            "AND (:rmUsername IS NULL OR p.recoveryManagerUsername = :rmUsername) " +
            "AND (:startDate IS NULL OR p.planDate >= :startDate) " +
            "AND (:endDate IS NULL OR p.planDate <= :endDate) " +
            "ORDER BY p.planDate DESC, p.id DESC")
    org.springframework.data.domain.Page<RecoveryFieldDayPlan> searchHistory(
            @org.springframework.data.repository.query.Param("agencyId") Long agencyId,
            @org.springframework.data.repository.query.Param("rmUsername") String rmUsername,
            @org.springframework.data.repository.query.Param("startDate") LocalDate startDate,
            @org.springframework.data.repository.query.Param("endDate") LocalDate endDate,
            org.springframework.data.domain.Pageable pageable);
}
