package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontinePackProgressStatus;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.IsoFields;
import java.util.List;

/** Relances quotidiennes : besoins en articles (E10), prise en charge dépassée (Q-14) et synthèse du lundi. */
@Component
@RequiredArgsConstructor
public class TontineNotificationScheduler {

    public static final String ACK_DELAY_DAYS = "TONTINE_ENROLMENT_ACK_DELAY_DAYS";
    static final int DEFAULT_ACK_DELAY_DAYS = 2;

    private final TontineMemberRepository memberRepository;
    private final TontineSessionRepository sessionRepository;
    private final TontinePackTrackingAndDeliveryService trackingService;
    private final ParameterService parameterService;
    private final TontineNotifier notifier;
    private final Clock clock;

    /** Instantané des besoins, toutes agences ; un rejeu le même jour met à jour les mêmes lignes. */
    @Scheduled(cron = "0 0 5 * * *")
    @SchedulerLock(name = "tontinePackNeedSnapshot", lockAtLeastFor = "PT1M", lockAtMostFor = "PT1H")
    @Transactional
    public void snapshotNeeds() {
        sessionRepository.findAll().stream()
                .filter(s -> s.getStatus() == TontineSessionStatus.ACTIVE)
                .forEach(session -> trackingService.computeAndSaveNeeds(session.getId(), null));
    }

    @Scheduled(cron = "0 30 6 * * *")
    @SchedulerLock(name = "tontinePackNotifications", lockAtLeastFor = "PT1M", lockAtMostFor = "PT1H")
    @Transactional
    public void run() {
        LocalDate today = LocalDate.now(clock);
        int delay = delayDays();
        LocalDateTime limit = LocalDateTime.now(clock).minusDays(delay);
        memberRepository.findByAcknowledgementStatusInAndStateOrderByRegistrationDateAsc(
                        List.of(TontineAcknowledgementStatus.PENDING), State.ENABLED)
                .stream()
                .filter(m -> m.getRegistrationDate() != null && m.getRegistrationDate().isBefore(limit))
                .forEach(m -> notifier.overdue(m, delay));

        if (today.getDayOfWeek() != DayOfWeek.MONDAY) {
            return;
        }
        String week = today.get(IsoFields.WEEK_BASED_YEAR) + "-" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        sessionRepository.findAll().stream()
                .filter(s -> s.getStatus() == TontineSessionStatus.ACTIVE)
                .forEach(session -> {
                    long behind = trackingService.listMemberProgress(session.getId(), null, null, null).stream()
                            .filter(row -> row.status() == TontinePackProgressStatus.BEHIND)
                            .count();
                    long toBuy = trackingService.computeNeedsReadOnly(session.getId(), null).stream()
                            .filter(row -> row.toBuyQty() > 0)
                            .count();
                    if (behind > 0 || toBuy > 0) {
                        notifier.weeklyDigest(session.getId(), week, behind, toBuy);
                    }
                });
    }

    private int delayDays() {
        String raw = parameterService.getValue(ACK_DELAY_DAYS);
        try {
            int value = raw == null || raw.isBlank() ? DEFAULT_ACK_DELAY_DAYS : Integer.parseInt(raw.trim());
            return value > 0 ? value : DEFAULT_ACK_DELAY_DAYS;
        } catch (NumberFormatException ignored) {
            return DEFAULT_ACK_DELAY_DAYS;
        }
    }
}
