package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.AgencyDayCheck;
import com.optimize.elykia.finance.api.AgencyDayClosePort;
import com.optimize.elykia.finance.domain.CommercialCashDay;
import com.optimize.elykia.finance.domain.FinanceDay;
import com.optimize.elykia.finance.domain.FinanceDayStatus;
import com.optimize.elykia.finance.domain.RemittanceStatus;
import com.optimize.elykia.finance.domain.TreasuryAccount;
import com.optimize.elykia.finance.domain.TreasuryAccountClosure;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDayRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceSessionRemittanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.TreasuryAccountClosureRepository;
import com.optimize.elykia.finance.web.dto.AgencyClosureSheet;
import com.optimize.elykia.finance.web.dto.CashAccountClosureView;
import com.optimize.elykia.finance.web.dto.CashCountRequest;
import com.optimize.elykia.finance.web.dto.CloseCashAccountRequest;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class FinanceAgencyCloseService implements AgencyDayClosePort {

    static final String OFFICIAL_NOTE = "Arrêtée par la clôture d'agence, non comptée.";

    private static final Set<TreasuryAccountKind> CLOSABLE = EnumSet.of(
            TreasuryAccountKind.GUICHET, TreasuryAccountKind.COFFRE,
            TreasuryAccountKind.FLOOZ, TreasuryAccountKind.MIXX_BY_YAS);

    private final TreasuryLedgerService treasury;
    private final TreasuryAccountClosureRepository closures;
    private final FinanceDayRepository financeDays;
    private final FinanceSessionRemittanceRepository sessionRemittances;
    private final CommercialCashDayRepository commercialDays;
    private final PdfHtmlRenderer pdf;
    private final UserService users;

    public FinanceAgencyCloseService(
            TreasuryLedgerService treasury,
            TreasuryAccountClosureRepository closures,
            FinanceDayRepository financeDays,
            FinanceSessionRemittanceRepository sessionRemittances,
            CommercialCashDayRepository commercialDays,
            PdfHtmlRenderer pdf,
            UserService users,
            org.springframework.context.ApplicationEventPublisher events) {
        this.treasury = treasury;
        this.closures = closures;
        this.financeDays = financeDays;
        this.sessionRemittances = sessionRemittances;
        this.commercialDays = commercialDays;
        this.pdf = pdf;
        this.users = users;
        this.events = events;
    }

    private final org.springframework.context.ApplicationEventPublisher events;

    public AgencyClosureSheet sheet(LocalDate date) {
        Long agencyId = requireAgency();
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        return sheet(agencyId, businessDate);
    }

    public CashAccountClosureView closeAccount(CloseCashAccountRequest request) {
        if (request == null || request.accountId() == null) {
            throw new CustomValidationException("Indiquez la caisse à arrêter.");
        }
        Long agencyId = requireAgency();
        LocalDate businessDate = request.businessDate() == null ? LocalDate.now() : request.businessDate();
        treasury.ensureDefaults(agencyId);
        TreasuryAccount account = requireClosable(agencyId, request.accountId());
        assertCanClose(account);
        TreasuryAccountClosure existing = closures.findByAccountIdAndBusinessDate(account.getId(), businessDate).orElse(null);
        if (existing != null) {
            return toView(account, existing);
        }
        var counted = treasury.count(new CashCountRequest(
                account.getId(), businessDate, request.lines(), request.countedAmount(), request.note()));
        TreasuryAccountClosure closure = new TreasuryAccountClosure();
        closure.setAccountId(account.getId());
        closure.setBusinessDate(businessDate);
        closure.setCalculatedAmount(counted.calculatedAmount());
        closure.setCountedAmount(counted.countedAmount());
        closure.setGapAmount(counted.gapAmount());
        closure.setNote(counted.note());
        closure.setClosedBy(currentUsername());
        closure.setClosedAt(LocalDateTime.now());
        closure.setClosedByAgencyClosure(false);
        closures.save(closure);
        return toView(account, closure);
    }

    public byte[] pdf(LocalDate date) {
        AgencyClosureSheet view = sheet(date);
        StringBuilder accounts = new StringBuilder();
        for (CashAccountClosureView account : view.accounts()) {
            accounts.append("<tr><td>").append(escape(account.label())).append("</td><td>")
                    .append(money(account.calculatedAmount())).append("</td><td>")
                    .append(account.closed() ? money(account.countedAmount()) : "—").append("</td><td>")
                    .append(escape(account.note())).append("</td></tr>");
        }
        StringBuilder days = new StringBuilder();
        for (CommercialCashDay day : commercialDays.findAllByAgencyIdAndBusinessDate(requireAgency(), view.date())) {
            days.append("<tr><td>").append(escape(day.getCommercialUsername())).append("</td><td>")
                    .append(money(day.getAmountDue())).append("</td><td>")
                    .append(money(day.getAmountDeposited())).append("</td><td>")
                    .append(money(day.getGapAmount())).append("</td></tr>");
        }
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Arrêté de caisse du %s</h1>
                <p>Journée : %s. Total des caisses arrêtées : %s</p>
                <table border="1" cellspacing="0" cellpadding="4">
                <tr><th>Caisse</th><th>Calculé</th><th>Compté</th><th>Note</th></tr>
                %s
                </table>
                <h2>Journées des commerciaux</h2>
                <table border="1" cellspacing="0" cellpadding="4">
                <tr><th>Commercial</th><th>À verser</th><th>Versé</th><th>Écart</th></tr>
                %s
                </table>
                </body></html>
                """.formatted(view.date(), view.status(), money(view.total()), accounts, days);
        return pdf.htmlToPdf(html, "Arrêté de caisse", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AgencyDayCheck> checks(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            return List.of();
        }
        List<AgencyDayCheck> checks = new ArrayList<>();
        long pending = sessionRemittances.countByAgencyIdAndStatusAndBusinessDate(
                agencyId, RemittanceStatus.PENDING, businessDate);
        checks.add(new AgencyDayCheck(
                "SESSION_REMITTANCES", "Remises de caisse réceptionnées", true, pending == 0,
                pending == 0 ? "Toutes les caisses du jour sont réceptionnées."
                        : pending + " caisse(s) encore à réceptionner."));
        List<TreasuryAccount> accounts = closable(agencyId);
        if (accounts.isEmpty()) {
            checks.add(new AgencyDayCheck(
                    "CASH_ACCOUNTS", "Caisses arrêtées", false, false,
                    "Les caisses seront arrêtées au solde calculé."));
            return checks;
        }
        Map<Long, TreasuryAccountClosure> closed = closures.findByAccountIdInAndBusinessDate(
                accounts.stream().map(TreasuryAccount::getId).toList(), businessDate).stream()
                .collect(Collectors.toMap(TreasuryAccountClosure::getAccountId, Function.identity()));
        long open = accounts.stream().filter(account -> !closed.containsKey(account.getId())).count();
        checks.add(new AgencyDayCheck(
                "CASH_ACCOUNTS", "Caisses arrêtées", false, open == 0,
                open == 0 ? "Chaque caisse a été arrêtée."
                        : open + " caisse(s) seront arrêtées au solde calculé."));
        accounts.stream().filter(account -> account.getKind() == TreasuryAccountKind.GUICHET).findFirst()
                .ifPresent(guichet -> {
                    BigDecimal balance = treasury.balance(guichet.getId());
                    boolean waiting = balance.signum() > 0;
                    checks.add(new AgencyDayCheck(
                            "GUICHET_BALANCE", "Guichet en attente de remise", false, !waiting,
                            waiting ? "Il reste " + money(balance) + " au guichet."
                                    : "Le guichet n'a pas d'espèces en attente."));
                });
        return checks;
    }

    @Override
    public void closeWithSale(Long agencyId, LocalDate businessDate, String waiverNote, String actor) {
        if (agencyId == null || businessDate == null) {
            return;
        }
        FinanceDay day = financeDays.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        if (day != null && day.getStatus() == FinanceDayStatus.CLOSED) {
            return;
        }
        treasury.ensureDefaults(agencyId);
        LocalDateTime now = LocalDateTime.now();
        for (TreasuryAccount account : closable(agencyId)) {
            if (closures.findByAccountIdAndBusinessDate(account.getId(), businessDate).isPresent()) {
                continue;
            }
            BigDecimal balance = treasury.balance(account.getId());
            TreasuryAccountClosure closure = new TreasuryAccountClosure();
            closure.setAccountId(account.getId());
            closure.setBusinessDate(businessDate);
            closure.setCalculatedAmount(balance);
            closure.setCountedAmount(balance);
            closure.setGapAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            closure.setNote(OFFICIAL_NOTE);
            closure.setClosedBy(actor);
            closure.setClosedAt(now);
            closure.setClosedByAgencyClosure(true);
            closures.save(closure);
        }
        if (day == null) {
            day = new FinanceDay();
            day.setAgencyId(agencyId);
            day.setBusinessDate(businessDate);
        }
        day.setStatus(FinanceDayStatus.CLOSED);
        day.setClosedBy(actor);
        day.setClosedAt(now);
        day.setWaiverNote(blank(waiverNote));
        financeDays.save(day);
        events.publishEvent(new com.optimize.elykia.finance.event.FinanceDayClosedEvent(agencyId, businessDate));
    }

    @Override
    public void reopenFromSale(Long agencyId, LocalDate businessDate, String reason, String actor) {
        FinanceDay day = financeDays.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        if (day == null || day.getStatus() != FinanceDayStatus.CLOSED) {
            return;
        }
        List<Long> ids = closable(agencyId).stream().map(TreasuryAccount::getId).toList();
        if (!ids.isEmpty()) {
            closures.deleteByAccountIdInAndBusinessDateAndClosedByAgencyClosureTrue(ids, businessDate);
        }
        day.setStatus(FinanceDayStatus.OPEN);
        day.setReopenedBy(actor);
        day.setReopenedAt(LocalDateTime.now());
        day.setReopenReason(blank(reason));
        financeDays.save(day);
        events.publishEvent(new com.optimize.elykia.finance.event.FinanceDayReopenedEvent(agencyId, businessDate));
    }

    private AgencyClosureSheet sheet(Long agencyId, LocalDate businessDate) {
        treasury.ensureDefaults(agencyId);
        List<TreasuryAccount> accounts = closable(agencyId);
        FinanceDay day = financeDays.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        String status = day == null || day.getStatus() == null ? FinanceDayStatus.OPEN.name() : day.getStatus().name();
        if (accounts.isEmpty()) {
            return new AgencyClosureSheet(
                    businessDate, status, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    List.of(), checks(agencyId, businessDate));
        }
        Map<Long, TreasuryAccountClosure> closed = closures.findByAccountIdInAndBusinessDate(
                accounts.stream().map(TreasuryAccount::getId).toList(), businessDate).stream()
                .collect(Collectors.toMap(TreasuryAccountClosure::getAccountId, Function.identity()));
        List<CashAccountClosureView> rows = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (TreasuryAccount account : accounts) {
            TreasuryAccountClosure closure = closed.get(account.getId());
            CashAccountClosureView row = closure == null
                    ? openView(account)
                    : toView(account, closure);
            rows.add(row);
            if (row.closed() && row.countedAmount() != null) {
                total = total.add(row.countedAmount());
            }
        }
        return new AgencyClosureSheet(businessDate, status, total.setScale(2, RoundingMode.HALF_UP), rows, checks(agencyId, businessDate));
    }

    private List<TreasuryAccount> closable(Long agencyId) {
        return treasury.listAccountsRaw(agencyId).stream()
                .filter(account -> CLOSABLE.contains(account.getKind()))
                .toList();
    }

    private TreasuryAccount requireClosable(Long agencyId, Long accountId) {
        return closable(agencyId).stream()
                .filter(account -> account.getId().equals(accountId))
                .findFirst()
                .orElseThrow(() -> new CustomValidationException("Cette caisse est introuvable."));
    }

    private void assertCanClose(TreasuryAccount account) {
        User user = users.getCurrentUser();
        boolean manager = FinanceAccess.has(user, UserPermissionConstant.FINANCE_DAY_CLOSE)
                || FinanceAccess.has(user, UserPermissionConstant.FINANCE_TREASURY_MOVE);
        boolean counter = manager || FinanceAccess.has(user, UserPermissionConstant.FINANCE_CASH_COUNT);
        boolean allowed = account.getKind() == TreasuryAccountKind.COFFRE ? manager : counter;
        if (!allowed) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à arrêter cette caisse.");
        }
    }

    private CashAccountClosureView openView(TreasuryAccount account) {
        return new CashAccountClosureView(
                account.getId(), account.getKind().name(), account.getLabel(),
                treasury.balance(account.getId()), null, null, false, false, null);
    }

    private static CashAccountClosureView toView(TreasuryAccount account, TreasuryAccountClosure closure) {
        return new CashAccountClosureView(
                account.getId(), account.getKind().name(), account.getLabel(),
                closure.getCalculatedAmount(), closure.getCountedAmount(), closure.getGapAmount(),
                true, closure.isClosedByAgencyClosure(), closure.getNote());
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            return "system";
        }
        return user.getUsername();
    }

    private static Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }

    private static String blank(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
