package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffContractAmendment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffContractAmendmentRepository extends JpaRepository<StaffContractAmendment, Long> {

    List<StaffContractAmendment> findByStaffContractIdOrderByAmendmentNumberDesc(Long staffContractId);

    int countByStaffContractId(Long staffContractId);
}
