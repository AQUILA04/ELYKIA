package com.optimize.elykia.payroll.infrastructure.persistence;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StaffExitSettlementRepository extends JpaRepository<StaffExitSettlement, Long> {

    List<StaffExitSettlement> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);

    List<StaffExitSettlement> findByAgencyIdOrderByIdDesc(Long agencyId);

    List<StaffExitSettlement> findAllByOrderByIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StaffExitSettlement s WHERE s.id = :id")
    Optional<StaffExitSettlement> lockById(@Param("id") Long id);
}
