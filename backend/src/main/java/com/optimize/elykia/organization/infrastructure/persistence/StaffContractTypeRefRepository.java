package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffContractTypeRef;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffContractTypeRefRepository extends JpaRepository<StaffContractTypeRef, String> {
    List<StaffContractTypeRef> findByActiveTrueOrderBySortOrderAsc();
}
