package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import com.optimize.elykia.finance.domain.FiscalYear;
import com.optimize.elykia.finance.domain.FiscalYearAgencyClosure;
import com.optimize.elykia.finance.domain.FiscalYearCheck;
import com.optimize.elykia.finance.domain.FiscalYearCheckCode;
import com.optimize.elykia.finance.domain.FiscalYearStatus;
import com.optimize.elykia.finance.domain.NonWorkingDay;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearAgencyClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearCheckRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalYearRepository;
import com.optimize.elykia.finance.infrastructure.persistence.NonWorkingDayRepository;
import com.optimize.elykia.finance.web.dto.FiscalYearViews;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Suivi et clôture des exercices annuels (plan year_end_closure §5). */
@Service
@Transactional
public class FiscalYearService {

    /** Premier exercice clôturé dans l'application : 2026 reste en dehors. */
    public static final int FIRST_YEAR = 2027;
    private static final int DEFAULT_COMPLEMENTARY_DAY = 15;

    private final FiscalYearRepository years;
    private final FiscalYearAgencyClosureRepository closures;
    private final FiscalYearCheckRepository confirmations;
    private final NonWorkingDayRepository nonWorkingDays;
    private final FinanceMonthClosureRepository months;
    private final CashGapRepository gaps;
    private final FinanceManagerRemittanceRepository remittances;
    private final AgencyRepository agencies;
    private final UserService users;
    private final Clock clock;

    public FiscalYearService(
            FiscalYearRepository years,
            FiscalYearAgencyClosureRepository closures,
            FiscalYearCheckRepository confirmations,
            NonWorkingDayRepository nonWorkingDays,
            FinanceMonthClosureRepository months,
            CashGapRepository gaps,
            FinanceManagerRemittanceRepository remittances,
            AgencyRepository agencies,
            UserService users,
            Clock clock) {
        this.years = years;
        this.closures = closures;
        this.confirmations = confirmations;
        this.nonWorkingDays = nonWorkingDays;
        this.months = months;
        this.gaps = gaps;
        this.remittances = remittances;
        this.agencies = agencies;
        this.users = users;
        this.clock = clock;
    }

    /** Exercices connus, et celui à traiter : le plus ancien terminé non clos, sinon l'année en cours. */
    @Transactional(readOnly = true)
    public FiscalYearViews.Years years() {
        int last = lastYear();
        List<Integer> all = IntStream.rangeClosed(FIRST_YEAR, last).boxed().toList();
        int current = all.stream().filter(year -> !years.existsByYearAndClosedAtIsNotNull(year))
                .findFirst().orElse(last);
        return new FiscalYearViews.Years(all, current);
    }

    @Transactional(readOnly = true)
    public FiscalYearViews.Overview overview(int year) {
        requireKnown(year);
        FiscalYear fiscalYear = years.findByYear(year).orElse(null);
        List<Agency> active = activeAgencies();
        Map<Long, FiscalYearAgencyClosure> byAgency = closures.findByYear(year).stream()
                .collect(Collectors.toMap(FiscalYearAgencyClosure::getAgencyId, Function.identity()));
        Long scope = AgencyContext.getCurrentAgencyId();
        List<FiscalYearViews.Agency> visible = active.stream()
                .filter(agency -> scope == null || scope.equals(agency.getId()))
                .map(agency -> agencyView(year, agency, byAgency.get(agency.getId())))
                .toList();
        int closedCount = (int) active.stream().filter(agency -> isClosed(byAgency.get(agency.getId()))).count();
        LocalDate lastWorkingDay = lastWorkingDay(year);
        boolean closed = fiscalYear != null && fiscalYear.getClosedAt() != null;
        return new FiscalYearViews.Overview(
                year,
                status(year, closed),
                lastWorkingDay,
                Math.max(0, ChronoUnit.DAYS.between(today(), lastWorkingDay)),
                LocalDate.of(year + 1, Month.JANUARY, 1),
                complementaryEnd(year, fiscalYear),
                closed ? fiscalYear.getClosedBy() : null,
                closed ? fiscalYear.getClosedAt() : null,
                active.size(),
                closedCount,
                visible);
    }

    public FiscalYearViews.Overview confirm(int year, Long agencyId, FiscalYearCheckCode code, boolean confirmed) {
        requireKnown(year);
        requireAgency(agencyId);
        requireAgencyOpen(year, agencyId);
        if (today().isBefore(LocalDate.of(year, Month.DECEMBER, 1))) {
            throw new CustomValidationException("La préparation s'ouvre le 1er décembre " + year + ".");
        }
        FiscalYearCheck existing = confirmations.findByYearAndAgencyIdAndCode(year, agencyId, code).orElse(null);
        if (confirmed && existing == null) {
            FiscalYearCheck check = new FiscalYearCheck();
            check.setYear(year);
            check.setAgencyId(agencyId);
            check.setCode(code);
            check.setConfirmedBy(currentUsername());
            check.setConfirmedAt(LocalDateTime.now(clock));
            confirmations.save(check);
        } else if (!confirmed && existing != null) {
            confirmations.delete(existing);
        }
        return overview(year);
    }

    public FiscalYearViews.Overview closeAgency(int year, Long agencyId) {
        requireKnown(year);
        requireAgency(agencyId);
        requireAgencyOpen(year, agencyId);
        for (FiscalYearViews.Check check : checks(year, agencyId)) {
            if (check.blocking() && !check.passed()) {
                throw new CustomValidationException("Clôture impossible. " + check.label());
            }
        }
        FiscalYearAgencyClosure closure = closures.findByYearAndAgencyId(year, agencyId).orElseGet(() -> {
            FiscalYearAgencyClosure created = new FiscalYearAgencyClosure();
            created.setYear(year);
            created.setAgencyId(agencyId);
            return created;
        });
        closure.setClosedBy(currentUsername());
        closure.setClosedAt(LocalDateTime.now(clock));
        closure.setReopenReason(null);
        closures.save(closure);
        return overview(year);
    }

    public FiscalYearViews.Overview reopenAgency(int year, Long agencyId, String reason) {
        requireAgency(agencyId);
        String motive = requireReason(reason);
        if (years.existsByYearAndClosedAtIsNotNull(year)) {
            throw new CustomValidationException("Rouvrez d'abord l'exercice de l'entreprise.");
        }
        FiscalYearAgencyClosure closure = closures.findByYearAndAgencyId(year, agencyId)
                .filter(FiscalYearService::isClosed)
                .orElseThrow(() -> new CustomValidationException("Cette agence n'est pas close."));
        closure.setClosedAt(null);
        closure.setClosedBy(null);
        closure.setReopenReason(motive);
        closures.save(closure);
        return overview(year);
    }

    public FiscalYearViews.Overview closeCompany(int year) {
        requireKnown(year);
        requireCompanyScope();
        if (!today().isAfter(LocalDate.of(year, Month.DECEMBER, 31))) {
            throw new CustomValidationException("L'exercice " + year + " n'est pas terminé.");
        }
        Set<Long> closed = closures.findByYear(year).stream()
                .filter(FiscalYearService::isClosed)
                .map(FiscalYearAgencyClosure::getAgencyId)
                .collect(Collectors.toSet());
        long open = activeAgencies().stream().filter(agency -> !closed.contains(agency.getId())).count();
        if (open > 0) {
            throw new CustomValidationException(open + " agence(s) ne sont pas closes.");
        }
        FiscalYear fiscalYear = row(year);
        if (fiscalYear.getClosedAt() == null) {
            fiscalYear.setClosedBy(currentUsername());
            fiscalYear.setClosedAt(LocalDateTime.now(clock));
            fiscalYear.setReopenReason(null);
            years.save(fiscalYear);
        }
        return overview(year);
    }

    public FiscalYearViews.Overview reopenCompany(int year, String reason) {
        requireCompanyScope();
        String motive = requireReason(reason);
        FiscalYear fiscalYear = years.findByYear(year)
                .filter(value -> value.getClosedAt() != null)
                .orElseThrow(() -> new CustomValidationException("Cet exercice n'est pas clos."));
        fiscalYear.setClosedAt(null);
        fiscalYear.setClosedBy(null);
        fiscalYear.setReopenReason(motive);
        years.save(fiscalYear);
        return overview(year);
    }

    public FiscalYearViews.Overview updateSettings(int year, LocalDate complementaryEnd) {
        requireKnown(year);
        requireCompanyScope();
        if (complementaryEnd == null || complementaryEnd.getYear() != year + 1
                || complementaryEnd.getMonth() != Month.JANUARY) {
            throw new CustomValidationException("La période complémentaire se termine en janvier " + (year + 1) + ".");
        }
        FiscalYear fiscalYear = row(year);
        if (fiscalYear.getClosedAt() != null) {
            throw new CustomValidationException("Cet exercice est clos.");
        }
        fiscalYear.setComplementaryEnd(complementaryEnd);
        years.save(fiscalYear);
        return overview(year);
    }

    @Transactional(readOnly = true)
    public List<FiscalYearViews.Holiday> holidays(int year) {
        return daysOf(year).stream()
                .map(day -> new FiscalYearViews.Holiday(day.getId(), day.getDate(), day.getLabel()))
                .toList();
    }

    public List<FiscalYearViews.Holiday> addHoliday(LocalDate date, String label) {
        requireCompanyScope();
        if (date == null || !StringUtils.hasText(label)) {
            throw new CustomValidationException("Indiquez la date et le nom du jour férié.");
        }
        if (nonWorkingDays.existsByDate(date)) {
            throw new CustomValidationException("Ce jour férié est déjà enregistré.");
        }
        NonWorkingDay day = new NonWorkingDay();
        day.setDate(date);
        day.setLabel(label.trim());
        nonWorkingDays.save(day);
        return holidays(date.getYear());
    }

    public void deleteHoliday(Long id) {
        requireCompanyScope();
        nonWorkingDays.deleteById(id);
    }

    /** Dernier jour de l'année qui n'est ni un dimanche ni un jour férié. */
    LocalDate lastWorkingDay(int year) {
        Set<LocalDate> off = daysOf(year).stream().map(NonWorkingDay::getDate).collect(Collectors.toSet());
        LocalDate day = LocalDate.of(year, Month.DECEMBER, 31);
        while (day.getDayOfWeek() == DayOfWeek.SUNDAY || off.contains(day)) {
            day = day.minusDays(1);
        }
        return day;
    }

    private FiscalYearStatus status(int year, boolean closed) {
        if (closed) {
            return FiscalYearStatus.CLOSED;
        }
        LocalDate today = today();
        if (today.getYear() < year) {
            return FiscalYearStatus.UPCOMING;
        }
        if (today.getYear() > year) {
            return FiscalYearStatus.CLOSING;
        }
        return today.getMonth() == Month.DECEMBER ? FiscalYearStatus.PREPARING : FiscalYearStatus.OPEN;
    }

    private FiscalYearViews.Agency agencyView(int year, Agency agency, FiscalYearAgencyClosure closure) {
        return new FiscalYearViews.Agency(
                agency.getId(),
                agency.getName(),
                isClosed(closure),
                closure == null ? null : closure.getClosedBy(),
                closure == null ? null : closure.getClosedAt(),
                closure == null ? null : closure.getReopenReason(),
                checks(year, agency.getId()));
    }

    private List<FiscalYearViews.Check> checks(int year, Long agencyId) {
        LocalDate start = LocalDate.of(year, Month.JANUARY, 1);
        LocalDate end = LocalDate.of(year, Month.DECEMBER, 31);
        List<FiscalYearViews.Check> checks = new ArrayList<>();
        boolean ended = today().isAfter(end);
        checks.add(automatic("YEAR_ENDED",
                ended ? "L'année est terminée." : "L'année " + year + " n'est pas terminée.", ended, null));
        long closedMonths = IntStream.rangeClosed(1, 12)
                .filter(month -> months.existsByAgencyIdAndMonthStartAndStatus(
                        agencyId, YearMonth.of(year, month).atDay(1), FinanceMonthStatus.CLOSED))
                .count();
        checks.add(automatic("MONTHS", closedMonths + " mois clos sur 12.", closedMonths == 12,
                "/finance/month-close"));
        long openGaps = gaps.countByAgencyIdAndStatusAndBusinessDateBetween(agencyId, CashGapStatus.OPEN, start, end);
        checks.add(automatic("GAPS",
                openGaps == 0 ? "Aucun écart de l'année n'est sans décision."
                        : openGaps + " écart(s) de l'année sont sans décision.",
                openGaps == 0, "/finance/gaps"));
        long pending = remittances.countOverlappingStatus(agencyId, RemittanceStatus.PENDING, start, end);
        checks.add(automatic("REMITTANCES",
                pending == 0 ? "Aucune remise de l'année n'est en attente."
                        : pending + " remise(s) de l'année sont en attente.",
                pending == 0, "/finance/remittances"));
        Map<FiscalYearCheckCode, FiscalYearCheck> confirmed = confirmations.findByYearAndAgencyId(year, agencyId)
                .stream().collect(Collectors.toMap(FiscalYearCheck::getCode, Function.identity()));
        for (FiscalYearCheckCode code : FiscalYearCheckCode.values()) {
            FiscalYearCheck check = confirmed.get(code);
            checks.add(new FiscalYearViews.Check(code.name(), code.label(), code.blocking(), check != null, true,
                    code.route(), check == null ? null : check.getConfirmedBy(),
                    check == null ? null : check.getConfirmedAt()));
        }
        return checks;
    }

    private static FiscalYearViews.Check automatic(String code, String label, boolean passed, String route) {
        return new FiscalYearViews.Check(code, label, true, passed, false, route, null, null);
    }

    private static boolean isClosed(FiscalYearAgencyClosure closure) {
        return closure != null && closure.getClosedAt() != null;
    }

    private List<NonWorkingDay> daysOf(int year) {
        return nonWorkingDays.findByDateBetweenOrderByDateAsc(
                LocalDate.of(year, Month.JANUARY, 1), LocalDate.of(year, Month.DECEMBER, 31));
    }

    private List<Agency> activeAgencies() {
        return agencies.findAllByActiveTrue().stream()
                .sorted(Comparator.comparing(Agency::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    private void requireAgency(Long agencyId) {
        Long scope = AgencyContext.getCurrentAgencyId();
        if (scope != null && !scope.equals(agencyId)) {
            throw new CustomValidationException("Accès refusé aux données d'une autre agence.");
        }
        if (activeAgencies().stream().noneMatch(agency -> agency.getId().equals(agencyId))) {
            throw new CustomValidationException("Agence introuvable.");
        }
    }

    private void requireAgencyOpen(int year, Long agencyId) {
        if (years.existsByYearAndClosedAtIsNotNull(year)
                || closures.existsByYearAndAgencyIdAndClosedAtIsNotNull(year, agencyId)) {
            throw new CustomValidationException("L'exercice " + year + " est clos.");
        }
    }

    private static void requireCompanyScope() {
        if (AgencyContext.getCurrentAgencyId() != null) {
            throw new CustomValidationException("Cette action concerne toute l'entreprise : quittez la vue d'agence.");
        }
    }

    private int lastYear() {
        return Math.max(FIRST_YEAR, today().getYear());
    }

    private void requireKnown(int year) {
        if (year < FIRST_YEAR || year > lastYear()) {
            throw new CustomValidationException("Cet exercice n'est pas disponible.");
        }
    }

    private static String requireReason(String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Indiquez le motif de la réouverture.");
        }
        return reason.trim();
    }

    private FiscalYear row(int year) {
        return years.findByYear(year).orElseGet(() -> {
            FiscalYear created = new FiscalYear();
            created.setYear(year);
            return created;
        });
    }

    private static LocalDate complementaryEnd(int year, FiscalYear fiscalYear) {
        return fiscalYear != null && fiscalYear.getComplementaryEnd() != null
                ? fiscalYear.getComplementaryEnd()
                : LocalDate.of(year + 1, Month.JANUARY, DEFAULT_COMPLEMENTARY_DAY);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        return user == null || !StringUtils.hasText(user.getUsername()) ? "system" : user.getUsername();
    }
}
