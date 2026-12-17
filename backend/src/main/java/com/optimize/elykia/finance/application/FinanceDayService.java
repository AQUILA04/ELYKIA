package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayRegularization;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRegularizationRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
public class FinanceDayService {

    private final FinanceDayRepository days;
    private final FinanceDayRegularizationRepository regularizations;
    private final FinanceMonthClosureRepository months;
    private final UserService users;
    private final FiscalYearGuard fiscalYears;

    public FinanceDayService(
            FinanceDayRepository days,
            FinanceDayRegularizationRepository regularizations,
            FinanceMonthClosureRepository months,
            UserService users,
            FiscalYearGuard fiscalYears) {
        this.days = days;
        this.regularizations = regularizations;
        this.months = months;
        this.users = users;
        this.fiscalYears = fiscalYears;
    }

    /**
     * Une journée sans ligne n'est pas close. Une journée close refuse l'écriture,
     * sauf la permission de régularisation, qui laisse une trace.
     */
    @Transactional
    public void ensureWritable(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            throw new CustomValidationException("Agence et date sont obligatoires.");
        }
        fiscalYears.ensureWritable(agencyId, businessDate);
        if (months.existsByAgencyIdAndMonthStartAndStatus(
                agencyId, businessDate.withDayOfMonth(1), FinanceMonthStatus.CLOSED)) {
            throw new CustomValidationException("Ce mois de caisse est clos.");
        }
        FinanceDay day = days.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        if (day == null || day.getStatus() != FinanceDayStatus.CLOSED) {
            return;
        }
        if (!canRegularize()) {
            throw new CustomValidationException("Cette journée de caisse est close.");
        }
        FinanceDayRegularization trace = new FinanceDayRegularization();
        trace.setAgencyId(agencyId);
        trace.setBusinessDate(businessDate);
        trace.setReason("Saisie autorisée sur une journée de caisse close");
        trace.setRecordedBy(currentUsername());
        trace.setRecordedAt(LocalDateTime.now());
        regularizations.save(trace);
    }

    /** Journée et mois encore ouverts pour cette agence, sans aucun effet de bord. */
    @Transactional(readOnly = true)
    public boolean isOpen(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            return false;
        }
        if (!fiscalYears.isWritable(agencyId, businessDate)) {
            return false;
        }
        if (months.existsByAgencyIdAndMonthStartAndStatus(
                agencyId, businessDate.withDayOfMonth(1), FinanceMonthStatus.CLOSED)) {
            return false;
        }
        FinanceDay day = days.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        return day == null || day.getStatus() != FinanceDayStatus.CLOSED;
    }

    /**
     * Première date ouverte à partir de {@code from}. Un encaissement terrain daté d'une journée close
     * n'est jamais refusé : il est inscrit sur la première journée ouverte qui suit.
     */
    @Transactional(readOnly = true)
    public LocalDate firstOpenDate(Long agencyId, LocalDate from) {
        LocalDate candidate = from;
        for (int attempt = 0; attempt < 400; attempt++) {
            if (isOpen(agencyId, candidate)) {
                return candidate;
            }
            candidate = candidate.plusDays(1);
        }
        throw new CustomValidationException("Aucune journée de caisse ouverte après le " + from + ".");
    }

    private boolean canRegularize() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> UserPermissionConstant.FINANCE_DAY_REGULARIZE.equals(authority.getAuthority()));
    }

    private String currentUsername() {
        if (users.getCurrentUser() == null || users.getCurrentUser().getUsername() == null) {
            return "system";
        }
        return users.getCurrentUser().getUsername();
    }
}
