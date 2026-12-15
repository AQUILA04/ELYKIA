package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffJobRoleRef;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffJobRoleRefRepository extends JpaRepository<StaffJobRoleRef, String> {
    List<StaffJobRoleRef> findByActiveTrueOrderBySortOrderAsc();
}
