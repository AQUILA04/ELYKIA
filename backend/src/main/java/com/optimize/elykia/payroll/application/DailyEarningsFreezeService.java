package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.event.FinanceDayClosedEvent;
import com.optimize.elykia.finance.event.FinanceDayReopenedEvent;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollEarningStatus;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollRunStatus;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollRunRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * La clôture de journée fige les gains du jour. La réouverture ne défige
 * que les gains qui ne sont pas déjà pris dans une campagne validée.
 */
@Service
@RequiredArgsConstructor
public class DailyEarningsFreezeService {

    private static final EnumSet<PayrollRunStatus> VALIDATED_RUNS = EnumSet.of(
            PayrollRunStatus.VALIDATED, PayrollRunStatus.PARTIALLY_PAID,
            PayrollRunStatus.PAID, PayrollRunStatus.CLOSED);

    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final PayrollRunRepository runRepository;
    private final StaffMemberRepository staffMemberRepository;
    private final DailyEarningsVolumeService volumeService;
    private final Clock clock;

    @EventListener
    @Transactional
    public void onDayClosed(FinanceDayClosedEvent event) {
        if (event == null || event.agencyId() == null || event.businessDate() == null) {
            throw new CustomValidationException(
                    "Clôture de journée incomplète : les gains du jour ne peuvent pas être figés.");
        }
        for (StaffMember member : staffMemberRepository.search(event.agencyId(), null, null, null)) {
            volumeService.recompute(member.getId(), event.businessDate());
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (PayrollDailyEarning earning : earningsOfAgencyDay(event.agencyId(), event.businessDate())) {
            if (earning.getStatus() == PayrollEarningStatus.PROVISIONAL) {
                earning.setStatus(PayrollEarningStatus.FROZEN);
                earning.setFrozenAt(now);
                dailyEarningRepository.save(earning);
            }
        }
    }

    @EventListener
    @Transactional
    public void onDayReopened(FinanceDayReopenedEvent event) {
        if (event == null || event.agencyId() == null || event.businessDate() == null) {
            throw new CustomValidationException(
                    "Réouverture de journée incomplète : les gains du jour ne peuvent pas être revus.");
        }
        for (PayrollDailyEarning earning : earningsOfAgencyDay(event.agencyId(), event.businessDate())) {
            if (earning.getStatus() != PayrollEarningStatus.FROZEN || takenByValidatedRun(earning)) {
                continue;
            }
            earning.setStatus(PayrollEarningStatus.PROVISIONAL);
            earning.setFrozenAt(null);
            dailyEarningRepository.save(earning);
        }
    }

    private Iterable<PayrollDailyEarning> earningsOfAgencyDay(Long agencyId, java.time.LocalDate businessDate) {
        Map<Long, PayrollDailyEarning> byId = new LinkedHashMap<>();
        for (PayrollDailyEarning earning : dailyEarningRepository.findByAgencyIdAndBusinessDate(agencyId, businessDate)) {
            byId.put(earning.getId(), earning);
        }
        for (StaffMember member : staffMemberRepository.search(agencyId, null, null, null)) {
            dailyEarningRepository.findByStaffMemberIdAndBusinessDate(member.getId(), businessDate)
                    .ifPresent(earning -> byId.put(earning.getId(), earning));
        }
        return byId.values();
    }

    private boolean takenByValidatedRun(PayrollDailyEarning earning) {
        if (earning.getPayrollRunId() == null) {
            return false;
        }
        return runRepository.findById(earning.getPayrollRunId())
                .map(PayrollRun::getStatus)
                .filter(VALIDATED_RUNS::contains)
                .isPresent();
    }
}
