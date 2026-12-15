package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffChangeHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffChangeHistoryRepository extends JpaRepository<StaffChangeHistory, Long> {
    List<StaffChangeHistory> findByStaffMemberIdOrderByOccurredAtDesc(Long staffMemberId);
}
