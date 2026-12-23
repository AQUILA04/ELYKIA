package com.optimize.elykia.organization.application;

import com.optimize.elykia.organization.domain.StaffAlertLog;
import com.optimize.elykia.organization.domain.StaffAlertType;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.infrastructure.persistence.StaffAlertLogRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StaffContractAlertScheduler {

    public static final List<Integer> THRESHOLD_DAYS = List.of(30, 15, 7, 0);

    private final StaffContractRepository contractRepository;
    private final StaffAlertLogRepository alertLogRepository;
    private final Clock clock;

    @Scheduled(cron = "0 30 6 * * *")
    @SchedulerLock(name = "staffContractAlerts", lockAtLeastFor = "PT2M", lockAtMostFor = "PT30M")
    @Transactional
    public void scheduledScanAndEmitAlerts() {
        scanAndEmitAlerts();
    }

    @Transactional
    public int scanAndEmitAlerts() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        int emitted = 0;

        for (StaffContract contract : contractRepository.findActiveWithAlertableDates()) {
            if (contract.getEndDate() != null) {
                emitted += emitAlerts(contract, StaffAlertType.CONTRACT_EXPIRY, contract.getEndDate(), today, now);
            }
            if (contract.getProbationEndDate() != null) {
                emitted += emitAlerts(contract, StaffAlertType.PROBATION_END, contract.getProbationEndDate(), today, now);
            }
        }
        if (emitted > 0) {
            log.info("[StaffContractAlertScheduler] {} alerte(s) emise(s) le {}", emitted, today);
        }
        return emitted;
    }

    @Transactional(readOnly = true)
    public List<StaffAlertLog> listRecentAlerts() {
        return alertLogRepository.findTop100ByOrderBySentAtDesc();
    }

    private int emitAlerts(
            StaffContract contract,
            StaffAlertType alertType,
            LocalDate targetDate,
            LocalDate today,
            LocalDateTime now) {
        long daysUntil = ChronoUnit.DAYS.between(today, targetDate);
        if (daysUntil < 0) {
            return 0;
        }
        int created = 0;
        for (int threshold : THRESHOLD_DAYS) {
            boolean alreadySent = alertLogRepository.existsByStaffContractIdAndAlertTypeAndThresholdDays(
                    contract.getId(), alertType, threshold);
            if (daysUntil <= threshold && !alreadySent) {
                StaffAlertLog entry = new StaffAlertLog();
                entry.setStaffContractId(contract.getId());
                entry.setStaffMemberId(contract.getStaffMemberId());
                entry.setAlertType(alertType);
                entry.setThresholdDays(threshold);
                entry.setTargetDate(targetDate);
                entry.setSentAt(now);
                entry.setChannel("IN_APP");
                entry.setRecipientSummary("Agence #" + contract.getAgencyId());
                alertLogRepository.save(entry);
                created++;
            }
        }
        return created;
    }
}
