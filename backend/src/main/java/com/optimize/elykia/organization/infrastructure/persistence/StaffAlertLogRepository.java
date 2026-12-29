package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffAlertLog;
import com.optimize.elykia.organization.domain.StaffAlertType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffAlertLogRepository extends JpaRepository<StaffAlertLog, Long> {

    boolean existsByStaffContractIdAndAlertTypeAndThresholdDays(
            Long staffContractId, StaffAlertType alertType, int thresholdDays);

    boolean existsByStaffDocumentIdAndAlertTypeAndThresholdDays(
            Long staffDocumentId, StaffAlertType alertType, int thresholdDays);

    List<StaffAlertLog> findByStaffContractId(Long staffContractId);

    List<StaffAlertLog> findTop100ByOrderBySentAtDesc();
}
