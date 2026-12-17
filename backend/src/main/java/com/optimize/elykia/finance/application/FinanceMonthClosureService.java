package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CashGapStatus;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.FinanceMonthClosure;
import com.optimize.elykia.finance.domain.FinanceMonthStatus;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.ExpenseRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceManagerRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceMonthClosureRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryMovementRepository;
import com.optimize.elykia.finance.web.dto.CloseMonthRequest;
import com.optimize.elykia.finance.web.dto.MonthCheckView;
import com.optimize.elykia.finance.web.dto.MonthClosureView;
import com.optimize.elykia.finance.web.dto.ReopenMonthRequest;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional
public class FinanceMonthClosureService {

    private final FinanceMonthClosureRepository months;
    private final FinanceDayRepository days;
    private final CommercialCashDayRepository commercialDays;
    private final CashGapRepository gaps;
    private final FinanceManagerRemittanceRepository remittances;
    private final ExpenseRepository expenses;
    private final TreasuryAccountRepository accounts;
    private final TreasuryMovementRepository movements;
    private final PdfHtmlRenderer pdf;
    private final UserService users;
    private final java.time.Clock clock;
    private final FiscalYearGuard fiscalYears;

    public FinanceMonthClosureService(
            FinanceMonthClosureRepository months,
            FinanceDayRepository days,
            CommercialCashDayRepository commercialDays,
            CashGapRepository gaps,
            FinanceManagerRemittanceRepository remittances,
            ExpenseRepository expenses,
            TreasuryAccountRepository accounts,
            TreasuryMovementRepository movements,
            PdfHtmlRenderer pdf,
            UserService users,
            java.time.Clock clock,
            FiscalYearGuard fiscalYears) {
        this.months = months;
        this.days = days;
        this.commercialDays = commercialDays;
        this.gaps = gaps;
        this.remittances = remittances;
        this.expenses = expenses;
        this.accounts = accounts;
        this.movements = movements;
        this.pdf = pdf;
        this.users = users;
        this.clock = clock;
        this.fiscalYears = fiscalYears;
    }

    @Transactional(readOnly = true)
    public MonthClosureView review(String month) {
        YearMonth period = period(month);
        return toView(requireAgency(), period, current(requireAgency(), period));
    }

    public MonthClosureView close(String month, CloseMonthRequest request) {
        require(UserPermissionConstant.FINANCE_MONTH_CLOSE, "Vous n'êtes pas autorisé à clôturer le mois.");
        YearMonth period = period(month);
        Long agencyId = requireAgency();
        FinanceMonthClosure closure = current(agencyId, period);
        if (closure.getStatus() == FinanceMonthStatus.CLOSED) {
            return toView(agencyId, period, closure);
        }
        List<MonthCheckView> checks = checks(agencyId, period);
        for (MonthCheckView check : checks) {
            if (check.blocking() && !check.passed()) {
                throw new CustomValidationException(check.label());
            }
        }
        if (request == null || request.statementBalance() == null) {
            throw new CustomValidationException("Indiquez le solde du relevé bancaire.");
        }
        BigDecimal bank = bankBalance(agencyId, period.atEndOfMonth());
        BigDecimal statement = request.statementBalance().setScale(2, RoundingMode.HALF_UP);
        BigDecimal gap = statement.subtract(bank).setScale(2, RoundingMode.HALF_UP);
        if (gap.signum() != 0 && !StringUtils.hasText(request.note())) {
            throw new CustomValidationException("Indiquez le motif de l'écart avec le relevé bancaire.");
        }
        closure.setStatus(FinanceMonthStatus.CLOSED);
        closure.setStatementBalance(statement);
        closure.setBankBalance(bank);
        closure.setGapAmount(gap);
        closure.setGapNote(blank(request.note()));
        closure.setClosedBy(currentUsername());
        closure.setClosedAt(LocalDateTime.now());
        closure.setReopenReason(null);
        return toView(agencyId, period, months.save(closure));
    }

    public MonthClosureView reopen(String month, ReopenMonthRequest request) {
        require(UserPermissionConstant.FINANCE_DAY_REOPEN, "Vous n'êtes pas autorisé à rouvrir le mois.");
        if (request == null || !StringUtils.hasText(request.reason())) {
            throw new CustomValidationException("Indiquez le motif de la réouverture.");
        }
        YearMonth period = period(month);
        Long agencyId = requireAgency();
        fiscalYears.ensureWritable(agencyId, period.atDay(1));
        FinanceMonthClosure closure = months.findByAgencyIdAndMonthStart(agencyId, period.atDay(1))
                .orElseThrow(() -> new CustomValidationException("Ce mois n'est pas clos."));
        if (closure.getStatus() != FinanceMonthStatus.CLOSED) {
            return toView(agencyId, period, closure);
        }
        closure.setStatus(FinanceMonthStatus.OPEN);
        closure.setReopenReason(request.reason().trim());
        return toView(agencyId, period, months.save(closure));
    }

    public byte[] pdf(String month) {
        MonthClosureView view = review(month);
        StringBuilder html = new StringBuilder();
        html.append("<h1>Clôture du mois ").append(escape(view.month())).append("</h1>");
        html.append("<p>Statut : ").append("CLOSED".equals(view.status()) ? "Clos" : "Ouvert").append("</p>");
        html.append("<p>Solde banque calculé : ").append(view.bankBalance()).append("</p>");
        if (view.statementBalance() != null) {
            html.append("<p>Solde du relevé : ").append(view.statementBalance()).append("</p>");
            html.append("<p>Écart : ").append(view.gapAmount()).append("</p>");
        }
        html.append("<ul>");
        for (MonthCheckView check : view.checks()) {
            html.append("<li>").append(check.passed() ? "OK" : "À traiter").append(" — ")
                    .append(escape(check.label())).append("</li>");
        }
        html.append("</ul>");
        return pdf.htmlToPdf(html.toString(), "Clôture du mois", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public byte[] excel(String month) {
        MonthClosureView view = review(month);
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("Clôture");
            int index = 0;
            line(sheet, index++, "Mois", view.month());
            line(sheet, index++, "Statut", "CLOSED".equals(view.status()) ? "Clos" : "Ouvert");
            line(sheet, index++, "Solde banque", view.bankBalance().toPlainString());
            if (view.statementBalance() != null) {
                line(sheet, index++, "Solde du relevé", view.statementBalance().toPlainString());
                line(sheet, index++, "Écart", view.gapAmount().toPlainString());
            }
            for (MonthCheckView check : view.checks()) {
                line(sheet, index++, check.passed() ? "OK" : "À traiter", check.label());
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new CustomValidationException("Le rapport du mois n'a pas pu être préparé.");
        }
    }

    private static void line(org.apache.poi.ss.usermodel.Sheet sheet, int index, String label, String value) {
        org.apache.poi.ss.usermodel.Row row = sheet.createRow(index);
        row.createCell(0).setCellValue(label);
        row.createCell(1).setCellValue(value == null ? "" : value);
    }

    private MonthClosureView toView(Long agencyId, YearMonth period, FinanceMonthClosure closure) {
        BigDecimal bank = closure.getBankBalance() != null ? closure.getBankBalance() : bankBalance(agencyId, period.atEndOfMonth());
        return new MonthClosureView(
                period.toString(),
                closure.getStatus().name(),
                bank,
                closure.getStatementBalance(),
                closure.getGapAmount(),
                closure.getGapNote(),
                checks(agencyId, period));
    }

    private List<MonthCheckView> checks(Long agencyId, YearMonth period) {
        LocalDate start = period.atDay(1);
        LocalDate end = period.atEndOfMonth();
        List<MonthCheckView> checks = new ArrayList<>();
        checks.add(new MonthCheckView("MONTH_ENDED",
                period.atEndOfMonth().isBefore(LocalDate.now(clock))
                        ? "Le mois est terminé."
                        : "Le mois n'est pas terminé : sa clôture bloquerait toute écriture jusqu'à sa fin.",
                true, period.atEndOfMonth().isBefore(LocalDate.now(clock))));
        // Un jour sans ligne finance_day n'est pas arrêté : on part des jours qui ont eu de l'activité.
        java.util.Set<LocalDate> activeDates = new java.util.TreeSet<>(commercialDays.activeDates(agencyId, start, end));
        activeDates.addAll(movements.activeDates(agencyId, start, end));
        java.util.Set<LocalDate> closedDates = days.findByAgencyIdAndBusinessDateBetween(agencyId, start, end).stream()
                .filter(day -> day.getStatus() == FinanceDayStatus.CLOSED)
                .map(FinanceDay::getBusinessDate)
                .collect(java.util.stream.Collectors.toSet());
        long openDays = activeDates.stream().filter(date -> !closedDates.contains(date)).count();
        checks.add(new MonthCheckView("AGENCY_DAYS",
                openDays == 0 ? "Toutes les journées ouvertes du mois sont arrêtées."
                        : openDays + " journée(s) du mois ne sont pas arrêtées.",
                true, openDays == 0));
        long openGaps = gaps.countByAgencyIdAndStatusAndBusinessDateBetween(agencyId, CashGapStatus.OPEN, start, end);
        checks.add(new MonthCheckView("GAPS",
                openGaps == 0 ? "Aucun écart du mois n'est sans décision. Les reports passent au mois suivant."
                        : openGaps + " écart(s) du mois sont encore sans décision.",
                true, openGaps == 0));
        long pending = remittances.countOverlappingStatus(agencyId, RemittanceStatus.PENDING, start, end);
        checks.add(new MonthCheckView("REMITTANCES",
                pending == 0 ? "Aucune remise au gestionnaire de ce mois n'est en attente."
                        : pending + " remise(s) de ce mois sont encore en attente.",
                true, pending == 0));
        int looseExpenses = expenses.findGuichetCharges(agencyId, start, end).size();
        checks.add(new MonthCheckView("EXPENSES",
                looseExpenses == 0 ? "Les dépenses du guichet du mois sont dans une remise reçue."
                        : looseExpenses + " dépense(s) du guichet ne sont pas encore dans une remise reçue.",
                true, looseExpenses == 0));
        checks.add(new MonthCheckView("CREDITS",
                "Les avoirs des commerciaux restent disponibles le mois suivant.", false, true));
        checks.add(new MonthCheckView("REPORT",
                "Le rapport mensuel des commerciaux reste dans Pilotage.", false, true));
        return checks;
    }

    private BigDecimal bankBalance(Long agencyId, LocalDate until) {
        BigDecimal total = BigDecimal.ZERO;
        for (TreasuryAccount account : accounts.findByAgencyIdAndActiveTrueOrderByIdAsc(agencyId)) {
            if (account.getKind() != TreasuryAccountKind.BANQUE) {
                continue;
            }
            BigDecimal incoming = money(movements.sumIncomingUntil(account.getId(), until));
            BigDecimal outgoing = money(movements.sumOutgoingUntil(account.getId(), until));
            total = total.add(incoming.subtract(outgoing));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private FinanceMonthClosure current(Long agencyId, YearMonth period) {
        return months.findByAgencyIdAndMonthStart(agencyId, period.atDay(1)).orElseGet(() -> {
            FinanceMonthClosure created = new FinanceMonthClosure();
            created.setAgencyId(agencyId);
            created.setMonthStart(period.atDay(1));
            created.setStatus(FinanceMonthStatus.OPEN);
            return created;
        });
    }

    private static YearMonth period(String month) {
        if (!StringUtils.hasText(month)) {
            throw new CustomValidationException("Indiquez le mois.");
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException ex) {
            throw new CustomValidationException("Indiquez le mois.");
        }
    }

    private void require(String permission, String message) {
        if (!FinanceAccess.has(users.getCurrentUser(), permission)) {
            throw new CustomValidationException(message);
        }
    }

    private static Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            return "system";
        }
        return user.getUsername();
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String blank(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
