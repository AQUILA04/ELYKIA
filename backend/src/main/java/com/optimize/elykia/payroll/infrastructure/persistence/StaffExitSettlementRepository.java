package com.optimize.elykia.payroll.infrastructure.persistence;

import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffExitSettlementRepository extends JpaRepository<StaffExitSettlement, Long> {

    List<StaffExitSettlement> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);

    List<StaffExitSettlement> findByAgencyIdOrderByIdDesc(Long agencyId);

    List<StaffExitSettlement> findAllByOrderByIdDesc();
}
