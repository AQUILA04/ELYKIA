package com.optimize.elykia.customer.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Rappel de cotisation dans l'espace client (RG-82). Désactivé tant qu'aucun jour n'est paramétré.
 * Le texte ne cite ni coût, ni marge, ni part société (RG-83).
 */
@Component
@RequiredArgsConstructor
public class TontineContributionReminderJob {

    public static final String REMINDER_DAYS = "TONTINE_CONTRIBUTION_REMINDER_DAYS";
    public static final String REMINDER_MODE = "TONTINE_CONTRIBUTION_REMINDER_MODE";

    private final ParameterService parameterService;
    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final CustomerNotificationService notificationService;
    private final Clock clock;

    @Scheduled(cron = "0 0 8 * * *")
    @SchedulerLock(name = "tontineContributionReminder", lockAtLeastFor = "PT1M", lockAtMostFor = "PT1H")
    @Transactional
    public void run() {
        Set<DayOfWeek> days = configuredDays();
        LocalDate today = LocalDate.now(clock);
        if (!days.contains(today.getDayOfWeek())) {
            return;
        }
        int covered = "CUMULATED".equalsIgnoreCase(parameterService.getValue(REMINDER_MODE))
                ? daysSincePreviousReminder(days, today.getDayOfWeek())
                : 1;
        sessionRepository.findAll().stream()
                .filter(s -> s.getStatus() == TontineSessionStatus.ACTIVE)
                .flatMap(s -> memberRepository.findByTontineSession_IdAndState(s.getId(), State.ENABLED).stream())
                .filter(TontineContributionReminderJob::eligible)
                .forEach(m -> notificationService.notifyContributionReminder(
                        m.getClient().getId(), m.getId(), today,
                        m.getAmount().multiply(BigDecimal.valueOf(covered)).doubleValue()));
    }

    private static boolean eligible(TontineMember member) {
        return member.getClient() != null
                && member.getAmount() != null && member.getAmount().signum() > 0
                && member.getAcknowledgementStatus() != TontineAcknowledgementStatus.PENDING
                && member.getAcknowledgementStatus() != TontineAcknowledgementStatus.REJECTED;
    }

    static int daysSincePreviousReminder(Set<DayOfWeek> days, DayOfWeek today) {
        for (int back = 1; back < 7; back++) {
            if (days.contains(today.minus(back))) {
                return back;
            }
        }
        return 7;
    }

    private Set<DayOfWeek> configuredDays() {
        String raw = parameterService.getValue(REMINDER_DAYS);
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(value -> value.trim().toUpperCase())
                .flatMap(value -> Arrays.stream(DayOfWeek.values()).filter(d -> d.name().equals(value)))
                .collect(Collectors.toSet());
    }
}
