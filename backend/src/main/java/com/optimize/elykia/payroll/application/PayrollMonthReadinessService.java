package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollDailyEarningRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Refuse la préparation d'un mois dont une journée ou un écart n'est pas tranché. */
@Service
@RequiredArgsConstructor
public class PayrollMonthReadinessService {

    private final FinanceDayRepository financeDayRepository;
    private final CashGapRepository cashGapRepository;
    private final CommercialCashDayRepository commercialCashDayRepository;
    private final TreasuryMovementRepository treasuryMovementRepository;
    private final PayrollDailyEarningRepository dailyEarningRepository;
    private final AgencyRepository agencyRepository;

    @Transactional(readOnly = true)
    public void assertReady(Long agencyId, YearMonth month) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        List<String> blockers = new ArrayList<>();
        for (Long scopedAgency : agenciesToCheck(agencyId, start, end)) {
            collectDayBlockers(scopedAgency, start, end, blockers);
            collectGapBlockers(scopedAgency, start, end, blockers);
        }
        if (agencyId == null) {
            collectGapBlockers(null, start, end, blockers);
        }
        if (!blockers.isEmpty()) {
            throw new CustomValidationException(
                    "La paie de " + month + " ne peut pas être préparée : " + String.join(" ; ", blockers) + ".");
        }
    }

    private List<Long> agenciesToCheck(Long agencyId, LocalDate start, LocalDate end) {
        if (agencyId != null) {
            return List.of(agencyId);
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Agency agency : agencyRepository.findAllByActiveTrue()) {
            ids.add(agency.getId());
        }
        for (FinanceDay day : financeDayRepository.findByBusinessDateBetween(start, end)) {
            if (day.getAgencyId() != null) {
                ids.add(day.getAgencyId());
            }
        }
        return new ArrayList<>(ids);
    }

    private void collectDayBlockers(Long agencyId, LocalDate start, LocalDate end, List<String> blockers) {
        Set<LocalDate> closed = new TreeSet<>();
        for (FinanceDay day : financeDayRepository.findByAgencyIdAndBusinessDateBetween(agencyId, start, end)) {
            if (day.getStatus() == FinanceDayStatus.CLOSED) {
                closed.add(day.getBusinessDate());
            } else {
                blockers.add("journée " + day.getBusinessDate() + " agence " + agencyId + " non arrêtée");
            }
        }
        Set<LocalDate> active = new TreeSet<>(commercialCashDayRepository.activeDates(agencyId, start, end));
        active.addAll(treasuryMovementRepository.activeDates(agencyId, start, end));
        for (PayrollDailyEarning earning : dailyEarningRepository
                .findByAgencyIdAndBusinessDateBetweenOrderByBusinessDateDesc(agencyId, start, end)) {
            active.add(earning.getBusinessDate());
        }
        for (LocalDate date : active) {
            if (!closed.contains(date)) {
                String label = "journée " + date + " agence " + agencyId + " non arrêtée";
                if (!blockers.contains(label)) {
                    blockers.add(label);
                }
            }
        }
    }

    private void collectGapBlockers(Long agencyId, LocalDate start, LocalDate end, List<String> blockers) {
        List<CashGap> gaps = agencyId == null
                ? cashGapRepository.findByBusinessDateBetweenAndStatus(start, end, CashGapStatus.OPEN)
                : cashGapRepository.findByAgencyIdAndBusinessDateBetweenAndStatus(
                        agencyId, start, end, CashGapStatus.OPEN);
        for (CashGap gap : gaps) {
            blockers.add("écart de caisse " + gap.getBusinessDate() + " " + gap.getCommercialUsername()
                    + " non décidé");
        }
    }
}
