package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.CreditBalanceService;
import com.optimize.elykia.finance.application.FinanceGapService;
import com.optimize.elykia.finance.web.dto.CashGapView;
import com.optimize.elykia.finance.web.dto.CreditBalanceView;
import com.optimize.elykia.finance.web.dto.GapDecisionRequest;
import com.optimize.elykia.finance.web.dto.RefundCreditBalanceRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/finance")
@CrossOrigin
public class FinanceGapController {

    private static final String VIEW = "hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')";
    private static final String DECIDE = "hasAnyAuthority('"
            + UserPermissionConstant.FINANCE_GAP_DECIDE + "','"
            + UserPermissionConstant.FINANCE_GAP_WRITE_OFF + "')";
    private static final String REFUND = "hasAuthority('" + UserPermissionConstant.FINANCE_CREDIT_BALANCE_REFUND + "')";

    private final FinanceGapService gaps;
    private final CreditBalanceService credits;

    public FinanceGapController(FinanceGapService gaps, CreditBalanceService credits) {
        this.gaps = gaps;
        this.credits = credits;
    }

    @GetMapping("/gaps")
    @PreAuthorize(VIEW)
    public PageResponse<CashGapView> gaps(Pageable pageable) {
        return gaps.list(pageable);
    }

    @PostMapping("/gaps/{id}/decisions")
    @PreAuthorize(DECIDE)
    public CashGapView decide(@PathVariable Long id, @RequestBody GapDecisionRequest request) {
        return gaps.decide(id, request);
    }

    @GetMapping("/credit-balances")
    @PreAuthorize(VIEW)
    public List<CreditBalanceView> balances() {
        return credits.list();
    }

    @PostMapping("/credit-balances/refunds")
    @PreAuthorize(REFUND)
    public CreditBalanceView refund(@RequestBody RefundCreditBalanceRequest request) {
        return credits.refund(request);
    }
}
