package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StaffContractRepository extends JpaRepository<StaffContract, Long> {

    List<StaffContract> findByStaffMemberIdOrderByStartDateDesc(Long staffMemberId);

    Optional<StaffContract> findFirstByStaffMemberIdAndStatusOrderByStartDateDesc(
            Long staffMemberId, StaffContractStatus status);

    @Query("""
            SELECT c FROM StaffContract c
            WHERE c.staffMemberId = :staffMemberId
              AND c.status IN (
                    com.optimize.elykia.organization.domain.StaffContractStatus.ACTIVE,
                    com.optimize.elykia.organization.domain.StaffContractStatus.EXPIRING_SOON
              )
              AND c.state = com.optimize.common.entities.enums.State.ENABLED
            ORDER BY c.startDate DESC, c.id DESC
            """)
    List<StaffContract> findInForceByStaffMemberId(@Param("staffMemberId") Long staffMemberId);

    List<StaffContract> findByStatusOrderByStartDateDesc(StaffContractStatus status);

    @Query("""
            SELECT c FROM StaffContract c
            WHERE c.state <> com.optimize.common.entities.enums.State.DELETED
              AND (:agencyId IS NULL OR c.agencyId = :agencyId)
              AND (:staffMemberId IS NULL OR c.staffMemberId = :staffMemberId)
              AND (:status IS NULL OR c.status = :status)
            ORDER BY c.startDate DESC, c.id DESC
            """)
    List<StaffContract> search(
            @Param("agencyId") Long agencyId,
            @Param("staffMemberId") Long staffMemberId,
            @Param("status") StaffContractStatus status);

    @Query("""
            SELECT COUNT(c) > 0 FROM StaffContract c
            WHERE c.staffMemberId = :staffMemberId
              AND c.id <> :excludeId
              AND c.status IN (
                    com.optimize.elykia.organization.domain.StaffContractStatus.ACTIVE,
                    com.optimize.elykia.organization.domain.StaffContractStatus.EXPIRING_SOON,
                    com.optimize.elykia.organization.domain.StaffContractStatus.SUSPENDED
              )
              AND c.state = com.optimize.common.entities.enums.State.ENABLED
              AND c.startDate <= :endDate
              AND (c.endDate IS NULL OR c.endDate >= :startDate)
            """)
    boolean existsOverlappingActiveContract(
            @Param("staffMemberId") Long staffMemberId,
            @Param("excludeId") Long excludeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    @Query("""
            SELECT c FROM StaffContract c
            WHERE c.status IN (
                    com.optimize.elykia.organization.domain.StaffContractStatus.ACTIVE,
                    com.optimize.elykia.organization.domain.StaffContractStatus.EXPIRING_SOON,
                    com.optimize.elykia.organization.domain.StaffContractStatus.EXPIRED_NO_DECISION
              )
              AND c.state = com.optimize.common.entities.enums.State.ENABLED
              AND (c.endDate IS NOT NULL OR c.probationEndDate IS NOT NULL)
            """)
    List<StaffContract> findActiveWithAlertableDates();
}
