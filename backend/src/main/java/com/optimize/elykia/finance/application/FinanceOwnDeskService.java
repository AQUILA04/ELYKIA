package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CashGap;
import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import com.optimize.elykia.finance.domain.FinanceDaySheet;
import com.optimize.elykia.finance.domain.FinanceDeposit;
import com.optimize.elykia.finance.infrastructure.persistence.CashGapRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDaySheetRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositRepository;
import com.optimize.elykia.finance.web.dto.DaySheetView;
import com.optimize.elykia.finance.web.dto.OwnDepositView;
import com.optimize.elykia.finance.web.dto.OwnDeskView;
import com.optimize.elykia.finance.web.dto.OwnGapView;
import com.optimize.elykia.finance.web.dto.SignDaySheetRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class FinanceOwnDeskService {

    private final FinanceDepositRepository deposits;
    private final CashGapRepository gaps;
    private final CommercialCreditBalanceRepository credits;
    private final FinanceDaySheetRepository sheets;
    private final FinanceDayService financeDays;
    private final UserService users;
    private final java.time.Clock clock;

    public FinanceOwnDeskService(
            FinanceDepositRepository deposits,
            CashGapRepository gaps,
            CommercialCreditBalanceRepository credits,
            FinanceDaySheetRepository sheets,
            FinanceDayService financeDays,
            UserService users,
            java.time.Clock clock) {
        this.deposits = deposits;
        this.gaps = gaps;
        this.credits = credits;
        this.sheets = sheets;
        this.financeDays = financeDays;
        this.users = users;
        this.clock = clock;
    }

    public java.util.Map<String, Object> dayStatus() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        java.util.Map<String, Object> status = new java.util.LinkedHashMap<>();
        if (agencyId == null) {
            status.put("writable", false);
            status.put("message", "Aucune agence n'est sélectionnée.");
            return status;
        }
        try {
            financeDays.ensureWritable(agencyId, LocalDate.now(clock));
            status.put("writable", true);
        } catch (CustomValidationException ex) {
            status.put("writable", false);
            status.put("message", ex.getMessage());
        }
        return status;
    }

    public java.util.Map<String, Object> dayTicketing(java.util.Map<String, Object> body) {
        Long agencyId = requireAgency();
        financeDays.ensureWritable(agencyId, LocalDate.now(clock));
        double real = 0;
        if (body != null && body.get("totalAmount") instanceof Number number) {
            real = number.doubleValue();
        }
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("systemBalance", real);
        result.put("realBalance", real);
        result.put("status", "OK");
        return result;
    }

    @Transactional(readOnly = true)
    public OwnDeskView ownDesk() {
        Long agencyId = requireAgency();
        String username = requireUsername();
        CommercialCreditBalance credit = credits.findByAgencyIdAndCommercialUsername(agencyId, username).orElse(null);
        List<OwnDepositView> depositViews = deposits
                .findTop40ByAgencyIdAndCommercialUsernameOrderByBusinessDateDescIdDesc(agencyId, username)
                .stream()
                .map(this::deposit)
                .toList();
        List<OwnGapView> gapViews = gaps.findByAgencyIdAndCommercialUsernameOrderByBusinessDateDesc(agencyId, username)
                .stream()
                .map(this::gap)
                .toList();
        return new OwnDeskView(credit == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : money(credit.getBalance()),
                depositViews, gapViews);
    }

    @Transactional(readOnly = true)
    public DaySheetView sheet(String username, LocalDate date) {
        if (!StringUtils.hasText(username) || date == null) {
            return unsigned("", date);
        }
        return sheets.findByAgencyIdAndCommercialUsernameAndBusinessDate(requireAgency(), username.trim(), date)
                .map(this::toView)
                .orElseGet(() -> unsigned(username.trim(), date));
    }

    public DaySheetView sign(SignDaySheetRequest request) {
        if (request == null || request.businessDate() == null) {
            throw new CustomValidationException("Indiquez la date de la journée.");
        }
        Long agencyId = requireAgency();
        String username = requireUsername();
        financeDays.ensureWritable(agencyId, request.businessDate());
        FinanceDaySheet sheet = sheets
                .findByAgencyIdAndCommercialUsernameAndBusinessDate(agencyId, username, request.businessDate())
                .orElseGet(FinanceDaySheet::new);
        sheet.setAgencyId(agencyId);
        sheet.setCommercialUsername(username);
        sheet.setBusinessDate(request.businessDate());
        sheet.setCreditAmount(money(request.credit()));
        sheet.setTontineAmount(money(request.tontine()));
        sheet.setAdhesionAmount(money(request.adhesion()));
        sheet.setFieldControlAmount(money(request.fieldControl()));
        sheet.setTontineMembershipFeeAmount(money(request.tontineMembershipFee()));
        sheet.setNote(StringUtils.hasText(request.note()) ? request.note().trim() : null);
        sheet.setSignedAt(LocalDateTime.now(clock));
        return toView(sheets.save(sheet));
    }

    private OwnDepositView deposit(FinanceDeposit deposit) {
        return new OwnDepositView(
                deposit.getId(),
                deposit.getReceiptNumber(),
                deposit.getAuthenticityCode(),
                deposit.getBusinessDate(),
                money(deposit.getAmount()),
                deposit.getStatus() == null ? "" : deposit.getStatus().name());
    }

    private OwnGapView gap(CashGap gap) {
        BigDecimal remaining = money(gap.getAmount()).subtract(money(gap.getCoveredAmount()));
        return new OwnGapView(
                gap.getId(),
                gap.getBusinessDate(),
                remaining.setScale(2, RoundingMode.HALF_UP),
                gap.getStatus() == null ? "" : gap.getStatus().name(),
                gap.getDeferUntil(),
                gap.getNote());
    }

    private DaySheetView toView(FinanceDaySheet sheet) {
        return new DaySheetView(
                true,
                sheet.getCommercialUsername(),
                sheet.getBusinessDate(),
                money(sheet.getCreditAmount()),
                money(sheet.getTontineAmount()),
                money(sheet.getAdhesionAmount()),
                money(sheet.getFieldControlAmount()),
                money(sheet.getTontineMembershipFeeAmount()),
                sheet.getNote(),
                sheet.getSignedAt());
    }

    private static DaySheetView unsigned(String username, LocalDate date) {
        BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        return new DaySheetView(false, username, date, zero, zero, zero, zero, zero, null, null);
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private String requireUsername() {
        User user = users.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            throw new CustomValidationException("Aucun utilisateur n'est connecté.");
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
}
