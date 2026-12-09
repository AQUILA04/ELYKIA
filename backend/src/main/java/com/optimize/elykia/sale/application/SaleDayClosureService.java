package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.AgencyDayCheck;
import com.optimize.elykia.finance.api.AgencyDayClosePort;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.finance.domain.CashSalesRegisterStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashSalesRegisterSessionRepository;
import com.optimize.elykia.sale.domain.SaleDayClosure;
import com.optimize.elykia.sale.domain.SaleDayRegularization;
import com.optimize.elykia.sale.domain.SaleDayStatus;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancelRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCustomerReturnRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDayClosureRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDayRegularizationRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDiscountRequestRepository;
import com.optimize.elykia.sale.web.dto.SaleDayCheckView;
import com.optimize.elykia.sale.web.dto.SaleDayClosureView;
import com.optimize.elykia.sale.web.dto.SaleDayTotalView;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import jakarta.persistence.EntityManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class SaleDayClosureService {

    private static final String PAYMENTS_SQL = """
            SELECT mode, COALESCE(SUM(amount), 0)
            FROM cash_register_payment
            WHERE agency_id = :agencyId
              AND CAST(created_at AS date) = :businessDate
            GROUP BY mode
            """;

    private final SaleDayClosureRepository closures;
    private final SaleDayRegularizationRepository regularizations;
    private final CashSalesRegisterSessionRepository sessions;
    private final SaleDiscountRequestRepository discounts;
    private final SaleCancelRequestRepository cancellations;
    private final SaleCustomerReturnRepository returns;
    private final CreditRepository credits;
    private final EntityManager entityManager;
    private final UserService users;
    private final CommercialCashDayPort commercialDays;
    private final AgencyDayClosePort agencyDays;
    private SaleSettings settings;
    private java.util.List<com.optimize.elykia.sale.api.SaleDayClosureContributor> contributors = java.util.List.of();

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSettings(SaleSettings settings) {
        this.settings = settings;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setContributors(java.util.List<com.optimize.elykia.sale.api.SaleDayClosureContributor> contributors) {
        this.contributors = contributors != null ? contributors : java.util.List.of();
    }

    public SaleDayClosureService(
            SaleDayClosureRepository closures,
            SaleDayRegularizationRepository regularizations,
            CashSalesRegisterSessionRepository sessions,
            SaleDiscountRequestRepository discounts,
            SaleCancelRequestRepository cancellations,
            SaleCustomerReturnRepository returns,
            CreditRepository credits,
            EntityManager entityManager,
            UserService users,
            CommercialCashDayPort commercialDays,
            AgencyDayClosePort agencyDays) {
        this.closures = closures;
        this.regularizations = regularizations;
        this.sessions = sessions;
        this.discounts = discounts;
        this.cancellations = cancellations;
        this.returns = returns;
        this.credits = credits;
        this.entityManager = entityManager;
        this.users = users;
        this.commercialDays = commercialDays;
        this.agencyDays = agencyDays;
    }

    @Transactional(readOnly = true)
    public SaleDayClosureView sheet(LocalDate date) {
        Long agencyId = requireAgency();
        LocalDate businessDate = date == null ? LocalDate.now() : date;
        return toView(closures.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null), agencyId, businessDate);
    }

    @Transactional(readOnly = true)
    public List<SaleDayClosureView> recent() {
        Long agencyId = requireAgency();
        return closures.findTop15ByAgencyIdOrderByBusinessDateDesc(agencyId).stream()
                .map(row -> toView(row, agencyId, row.getBusinessDate()))
                .toList();
    }

    @Transactional
    public SaleDayClosureView close(LocalDate date, String waiverNote) {
        Long agencyId = requireAgency();
        LocalDate businessDate = requireDate(date);
        SaleDayClosure existing = closures.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        if (existing != null && existing.getStatus() == SaleDayStatus.CLOSED) {
            throw new CustomValidationException("Cette journée est déjà clôturée.");
        }
        SaleDayClosureView preview = toView(existing, agencyId, businessDate);
        boolean blocked = preview.checks().stream().anyMatch(check -> check.blocking() && !check.ok());
        if (blocked && (waiverNote == null || waiverNote.isBlank())) {
            throw new CustomValidationException("Un point bloque la clôture. Indiquez le motif pour clôturer quand même.");
        }
        SaleDayClosure row = existing == null ? new SaleDayClosure() : existing;
        row.setAgencyId(agencyId);
        row.setBusinessDate(businessDate);
        row.setStatus(SaleDayStatus.CLOSED);
        row.setClosedBy(currentUsername());
        row.setClosedAt(LocalDateTime.now());
        row.setWaiverNote(waiverNote == null || waiverNote.isBlank() ? null : waiverNote.trim());
        closures.save(row);
        if (agencyDays != null) {
            agencyDays.closeWithSale(agencyId, businessDate, row.getWaiverNote(), row.getClosedBy());
        }
        return toView(row, agencyId, businessDate);
    }

    @Transactional
    public SaleDayClosureView reopen(LocalDate date, String reason) {
        Long agencyId = requireAgency();
        LocalDate businessDate = requireDate(date);
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Indiquez le motif de réouverture.");
        }
        SaleDayClosure row = closures.findByAgencyIdAndBusinessDate(agencyId, businessDate)
                .orElseThrow(() -> new CustomValidationException("Cette journée n'est pas clôturée."));
        if (row.getStatus() != SaleDayStatus.CLOSED) {
            throw new CustomValidationException("Cette journée n'est pas clôturée.");
        }
        row.setStatus(SaleDayStatus.OPEN);
        row.setReopenedBy(currentUsername());
        row.setReopenedAt(LocalDateTime.now());
        row.setReopenReason(reason.trim());
        closures.save(row);
        if (agencyDays != null) {
            agencyDays.reopenFromSale(agencyId, businessDate, row.getReopenReason(), row.getReopenedBy());
        }
        return toView(row, agencyId, businessDate);
    }

    @Transactional(readOnly = true)
    public byte[] pdf(LocalDate date) {
        SaleDayClosureView view = sheet(date);
        StringBuilder rows = new StringBuilder();
        for (SaleDayCheckView check : view.checks()) {
            rows.append("<li>").append(check.ok() ? "OK" : "À voir").append(" — ")
                    .append(escape(check.label())).append(" — ").append(escape(check.detail())).append("</li>");
        }
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Clôture des ventes du %s</h1>
                <p>État : %s</p>
                <ul>%s</ul>
                <p>Chiffre d'affaires marchandises (caisse, crédit, tontine) %s · dont remises caisse %s</p>
                <p>Espèces %s · Flooz %s · Mixx by Yas %s</p>
                <p>%s</p>
                </body></html>
                """.formatted(view.date(), view.status(), rows, view.merchandiseRevenue(), view.discountAmount(),
                view.cashAmount(), view.floozAmount(), view.mixxByYasAmount(),
                escape(view.waiverNote() == null ? "" : view.waiverNote()));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        com.itextpdf.html2pdf.HtmlConverter.convertToPdf(html, out);
        return out.toByteArray();
    }

    /**
     * Une journée close refuse une nouvelle vente de cette date.
     * La permission de régularisation laisse passer et conserve une trace.
     */
    @Transactional
    public void ensureWritable(Long agencyId, LocalDate businessDate) {
        if (agencyId == null || businessDate == null) {
            return;
        }
        SaleDayClosure row = closures.findByAgencyIdAndBusinessDate(agencyId, businessDate).orElse(null);
        if (row == null || row.getStatus() != SaleDayStatus.CLOSED) {
            return;
        }
        if (!canRegularize()) {
            throw new CustomValidationException("Cette journée est clôturée.");
        }
        SaleDayRegularization trace = new SaleDayRegularization();
        trace.setAgencyId(agencyId);
        trace.setBusinessDate(businessDate);
        trace.setReason("Saisie autorisée sur une journée close");
        trace.setRecordedBy(currentUsername());
        trace.setRecordedAt(LocalDateTime.now());
        regularizations.save(trace);
    }

    private SaleDayClosureView toView(SaleDayClosure row, Long agencyId, LocalDate businessDate) {
        int openSessions = sessions.findByAgencyIdAndStatusOrderByOpenedAtDesc(agencyId, CashSalesRegisterStatus.OPEN).size();
        long pendingCancellations = cancellations.countByStatusAndAgencyId(SaleRequestStatus.PENDING, agencyId);
        long pendingReturns = returns.countByStatusAndAgencyId(SaleRequestStatus.PENDING, agencyId);
        long awaiting = credits.countAwaitingWarehouseDelivery(agencyId);
        long unsettledDays = commercialDays.unsettled(agencyId, businessDate);
        List<SaleDayCheckView> checks = new ArrayList<>();
        checks.add(new SaleDayCheckView("CASH_SESSIONS", "Sessions de caisse ouvertes", true, openSessions == 0,
                openSessions == 0 ? "Toutes les sessions sont closes." : openSessions + " session(s) encore ouverte(s)."));
        checks.add(new SaleDayCheckView("CANCELLATIONS", "Annulations en attente", true, pendingCancellations == 0,
                pendingCancellations + " demande(s)."));
        checks.add(new SaleDayCheckView("RETURNS", "Échanges en attente", true, pendingReturns == 0,
                pendingReturns + " demande(s)."));
        checks.add(new SaleDayCheckView("DELIVERY", "Ventes payées non remises", false, awaiting == 0,
                awaiting + " vente(s) en attente de remise magasin."));
        checks.add(new SaleDayCheckView("COMMERCIAL_DEPOSITS", "Journées des commerciaux versées", true, unsettledDays == 0,
                unsettledDays == 0
                        ? "Toutes les journées sont versées ou leur écart est décidé."
                        : unsettledDays + " journée(s) encore ouverte(s)."));
        if (agencyDays != null) {
            java.util.List<AgencyDayCheck> financeChecks = agencyDays.checks(agencyId, businessDate);
            if (financeChecks != null) {
                for (AgencyDayCheck check : financeChecks) {
                    checks.add(new SaleDayCheckView(check.code(), check.label(), check.blocking(), check.ok(), check.detail()));
                }
            }
        }
        if (contributors != null) {
            for (var contributor : contributors) {
                java.util.List<SaleDayCheckView> extra = contributor.additionalChecks(agencyId, businessDate);
                if (extra != null) {
                    checks.addAll(extra);
                }
            }
        }
        double cash = 0;
        double flooz = 0;
        double mixx = 0;
        double mobile = 0;
        var query = entityManager.createNativeQuery(PAYMENTS_SQL);
        query.setParameter("agencyId", agencyId);
        query.setParameter("businessDate", businessDate);
        for (Object result : query.getResultList()) {
            Object[] cells = (Object[]) result;
            double amount = cells[1] instanceof Number number ? number.doubleValue() : 0;
            switch (String.valueOf(cells[0])) {
                case "CASH" -> cash += amount;
                case "FLOOZ" -> flooz += amount;
                case "MIXX_BY_YAS" -> mixx += amount;
                default -> mobile += amount;
            }
        }
        List<SaleDayTotalView> totals = new ArrayList<>();
        double merchandise = 0;
        for (Object[] cells : credits.summarizeSalesByType(businessDate, businessDate, agencyId)) {
            String type = cells[0] == null ? null : String.valueOf(cells[0]);
            long count = cells[1] instanceof Number number ? number.longValue() : 0;
            double amount = cells[2] instanceof Number number ? number.doubleValue() : 0;
            totals.add(new SaleDayTotalView(type, count, amount));
            merchandise += amount;
        }
        Double discountSum = credits.sumDiscountsBetween(businessDate, businessDate, agencyId);
        double discount = discountSum != null ? discountSum : 0.0;
        java.time.LocalTime deadline = settings != null ? settings.dayCloseTime() : java.time.LocalTime.of(21, 0);
        boolean closed = row != null && row.getStatus() == SaleDayStatus.CLOSED;
        boolean pastDeadline = !closed && LocalDateTime.now().isAfter(businessDate.atTime(deadline));
        String status = row == null || row.getStatus() == null ? SaleDayStatus.OPEN.name() : row.getStatus().name();
        return new SaleDayClosureView(
                businessDate,
                status,
                checks,
                totals,
                cash,
                flooz,
                mixx,
                flooz + mixx + mobile,
                discount,
                merchandise,
                deadline,
                pastDeadline,
                row == null ? null : row.getClosedBy(),
                row == null ? null : row.getClosedAt(),
                row == null ? null : row.getWaiverNote());
    }

    private boolean canRegularize() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> UserPermissionConstant.SALE_DAY_REGULARIZE.equals(authority.getAuthority()));
    }

    private Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }

    private static LocalDate requireDate(LocalDate date) {
        if (date == null) {
            throw new CustomValidationException("Indiquez la date.");
        }
        return date;
    }

    private String currentUsername() {
        if (users.getCurrentUser() == null || users.getCurrentUser().getUsername() == null) {
            throw new CustomValidationException("Utilisateur introuvable.");
        }
        return users.getCurrentUser().getUsername();
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
