package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.service.ParameterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class TontineAmountHistoryHelper {

    private final ParameterService parameterService;

    public BigDecimal getApplicableAmountForDate(TontineMember member, LocalDate date, LocalDate referenceDate) {
        return applicableAmount(member.getAmount(), member.getAmountHistory(), date, referenceDate);
    }

    public BigDecimal getDailyAmountForMonth(TontineMember member, YearMonth month) {
        return getDailyAmountForMonth(member.getAmount(), member.getAmountHistory(), month);
    }

    /**
     * Mise en vigueur au dernier jour du mois.
     * La liste est lue telle quelle : la collection de l'entité n'est pas remplacée.
     */
    public BigDecimal getDailyAmountForMonth(
            BigDecimal currentAmount,
            List<TontineMemberAmountHistory> history,
            YearMonth month) {
        return stakeForMonth(currentAmount, history, month, false);
    }

    /**
     * Mise du mois. En lecture historique, un mois sans tranche vaut 0
     * lorsqu'un historique existe. Sans aucune tranche, la mise courante couvre la période.
     */
    public BigDecimal stakeForMonth(
            BigDecimal currentAmount,
            List<TontineMemberAmountHistory> history,
            YearMonth month,
            boolean historyOnly) {
        LocalDate lastDay = month.atEndOfMonth();
        if (historyOnly && history != null && !history.isEmpty() && !covers(history, lastDay)) {
            return TontineMoney.ZERO;
        }
        BigDecimal amount = applicableAmount(currentAmount, history, lastDay, lastDay);
        return TontineMoney.isPositive(amount) ? TontineMoney.of(amount) : TontineMoney.ZERO;
    }

    private boolean covers(List<TontineMemberAmountHistory> history, LocalDate day) {
        if (history == null || history.isEmpty() || day == null) {
            return false;
        }
        return history.stream().anyMatch(entry ->
                entry.getStartDate() != null
                        && !entry.getStartDate().isAfter(day)
                        && (entry.getEndDate() == null || !entry.getEndDate().isBefore(day)));
    }

    private BigDecimal applicableAmount(
            BigDecimal currentAmount,
            List<TontineMemberAmountHistory> history,
            LocalDate date,
            LocalDate referenceDate) {
        LocalDate lookupDate = date.withDayOfMonth(date.lengthOfMonth());
        if (lookupDate.isAfter(referenceDate)) {
            lookupDate = referenceDate;
        }
        final LocalDate endOfMonth = lookupDate;

        if (history == null || history.isEmpty()) {
            return currentAmount;
        }

        return history.stream()
                .filter(h -> h.getStartDate() != null && !h.getStartDate().isAfter(endOfMonth))
                .filter(h -> h.getEndDate() == null || !h.getEndDate().isBefore(endOfMonth))
                .sorted(Comparator.comparing(TontineMemberAmountHistory::getStartDate).reversed())
                .map(TontineMemberAmountHistory::getAmount)
                .findFirst()
                .orElse(currentAmount);
    }

    public LocalDate getEffectiveMemberStartDate(TontineMember member) {
        LocalDate startDate = member.getTontineSession().getStartDate();
        boolean useRegistrationDate = parameterService.isEnabled(
                TontineParameterConstant.USE_MEMBER_REGISTRATION_DATE_FOR_SHARE);
        if (useRegistrationDate && member.getRegistrationDate() != null) {
            LocalDate regDate = member.getRegistrationDate().toLocalDate();
            if (regDate.isAfter(startDate)) {
                startDate = regDate;
            }
        }
        return startDate;
    }
}
