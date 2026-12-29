package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.organization.domain.StaffAlertLog;
import com.optimize.elykia.organization.domain.StaffAlertType;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.domain.StaffDocument;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffAlertLogRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffDocumentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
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
    public static final int EXPIRING_SOON_DAYS = 30;

    private final StaffContractRepository contractRepository;
    private final StaffAlertLogRepository alertLogRepository;
    private final StaffDocumentRepository documentRepository;
    private final StaffMemberRepository staffMemberRepository;
    private final AppNotificationFacade notificationFacade;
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
            emitted += refreshContractStatus(contract, today);
            if (contract.getEndDate() != null) {
                if (contract.getStatus() == StaffContractStatus.EXPIRED_NO_DECISION) {
                    emitted += emitContractAlert(contract, StaffAlertType.EXPIRED_NO_DECISION,
                            contract.getEndDate(), 0, today, now, true);
                } else {
                    emitted += emitAlerts(contract, StaffAlertType.CONTRACT_EXPIRY, contract.getEndDate(), today, now);
                }
            }
            if (contract.getProbationEndDate() != null
                    && contract.getStatus() != StaffContractStatus.EXPIRED_NO_DECISION) {
                emitted += emitAlerts(contract, StaffAlertType.PROBATION_END, contract.getProbationEndDate(), today, now);
            }
        }

        for (StaffDocument document : documentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)) {
            emitted += emitDocumentAlerts(document, today, now);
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

    @Transactional
    public void resolveContractAlerts(Long contractId) {
        if (contractId == null) {
            return;
        }
        for (StaffAlertLog alert : alertLogRepository.findByStaffContractId(contractId)) {
            notificationFacade.resolveByTypeAndEntityId(
                    com.optimize.elykia.notification.api.AppNotificationType.STAFF_ALERT, alert.getId());
        }
    }

    private int refreshContractStatus(StaffContract contract, LocalDate today) {
        if (contract.getEndDate() == null) {
            return 0;
        }
        StaffContractStatus next = contract.getStatus();
        if (contract.getEndDate().isBefore(today)
                && (contract.getStatus() == StaffContractStatus.ACTIVE
                || contract.getStatus() == StaffContractStatus.EXPIRING_SOON)) {
            next = StaffContractStatus.EXPIRED_NO_DECISION;
        } else if (!contract.getEndDate().isBefore(today)
                && ChronoUnit.DAYS.between(today, contract.getEndDate()) <= EXPIRING_SOON_DAYS
                && contract.getStatus() == StaffContractStatus.ACTIVE) {
            next = StaffContractStatus.EXPIRING_SOON;
        }
        if (next != contract.getStatus()) {
            contract.setStatus(next);
            contractRepository.save(contract);
        }
        return 0;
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
                created += persistContractAlert(contract, alertType, threshold, targetDate, now);
            }
        }
        return created;
    }

    private int emitContractAlert(
            StaffContract contract,
            StaffAlertType alertType,
            LocalDate targetDate,
            int threshold,
            LocalDate today,
            LocalDateTime now,
            boolean allowPast) {
        if (!allowPast && targetDate.isBefore(today)) {
            return 0;
        }
        if (alertLogRepository.existsByStaffContractIdAndAlertTypeAndThresholdDays(
                contract.getId(), alertType, threshold)) {
            return 0;
        }
        return persistContractAlert(contract, alertType, threshold, targetDate, now);
    }

    private int persistContractAlert(
            StaffContract contract,
            StaffAlertType alertType,
            int threshold,
            LocalDate targetDate,
            LocalDateTime now) {
        StaffAlertLog entry = new StaffAlertLog();
        entry.setStaffContractId(contract.getId());
        entry.setStaffMemberId(contract.getStaffMemberId());
        entry.setAlertType(alertType);
        entry.setThresholdDays(threshold);
        entry.setTargetDate(targetDate);
        entry.setSentAt(now);
        entry.setChannel("IN_APP");
        entry.setRecipientSummary("Gestionnaire · agence #" + contract.getAgencyId());
        StaffAlertLog saved = alertLogRepository.save(entry);
        notificationFacade.notifyStaffAlert(
                saved.getId(),
                titleFor(alertType, threshold),
                messageFor(contract.getStaffMemberId(), alertType, threshold, targetDate),
                "/equipe/contracts");
        return 1;
    }

    private int emitDocumentAlerts(StaffDocument document, LocalDate today, LocalDateTime now) {
        long daysUntil = ChronoUnit.DAYS.between(today, document.getExpiresOn());
        int created = 0;
        if (daysUntil < 0) {
            if (!alertLogRepository.existsByStaffDocumentIdAndAlertTypeAndThresholdDays(
                    document.getId(), StaffAlertType.DOCUMENT_EXPIRY, 0)) {
                created += persistDocumentAlert(document, 0, now);
            }
            return created;
        }
        for (int threshold : THRESHOLD_DAYS) {
            if (daysUntil <= threshold
                    && !alertLogRepository.existsByStaffDocumentIdAndAlertTypeAndThresholdDays(
                    document.getId(), StaffAlertType.DOCUMENT_EXPIRY, threshold)) {
                created += persistDocumentAlert(document, threshold, now);
            }
        }
        return created;
    }

    private int persistDocumentAlert(StaffDocument document, int threshold, LocalDateTime now) {
        StaffAlertLog entry = new StaffAlertLog();
        entry.setStaffDocumentId(document.getId());
        entry.setStaffMemberId(document.getStaffMemberId());
        entry.setAlertType(StaffAlertType.DOCUMENT_EXPIRY);
        entry.setThresholdDays(threshold);
        entry.setTargetDate(document.getExpiresOn());
        entry.setSentAt(now);
        entry.setChannel("IN_APP");
        entry.setRecipientSummary("Gestionnaire · pièce " + document.getTitle());
        StaffAlertLog saved = alertLogRepository.save(entry);
        notificationFacade.notifyStaffAlert(
                saved.getId(),
                threshold == 0 && document.getExpiresOn().isBefore(LocalDate.now(clock))
                        ? "Pièce expirée"
                        : "Pièce bientôt expirée (J-" + threshold + ")",
                document.getTitle() + " · échéance " + document.getExpiresOn(),
                "/equipe/personnel");
        return 1;
    }

    private String titleFor(StaffAlertType type, int threshold) {
        return switch (type) {
            case CONTRACT_EXPIRY -> threshold == 0 ? "Contrat à échéance aujourd'hui" : "Contrat à échéance J-" + threshold;
            case PROBATION_END -> threshold == 0 ? "Fin de période d'essai aujourd'hui" : "Fin de période d'essai J-" + threshold;
            case DOCUMENT_EXPIRY -> "Pièce d'identité à échéance";
            case EXPIRED_NO_DECISION -> "Contrat expiré sans décision";
        };
    }

    private String messageFor(Long staffMemberId, StaffAlertType type, int threshold, LocalDate targetDate) {
        String who = staffMemberRepository.findById(staffMemberId)
                .map(StaffMember::getFullName)
                .orElse("Collaborateur #" + staffMemberId);
        return who + " · " + titleFor(type, threshold) + " · " + targetDate;
    }
}
