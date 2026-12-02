package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.application.FinanceDashboardService;
import com.optimize.elykia.finance.web.dto.FinanceDashboardView;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/finance")
@CrossOrigin
public class FinanceDashboardController {

    private final FinanceDashboardService dashboard;

    public FinanceDashboardController(FinanceDashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.FINANCE_VIEW + "')")
    public FinanceDashboardView dashboard() {
        return dashboard.dashboard();
    }
}
