package com.optimize.elykia.reporting.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.payroll.api.PayrollReportingApi;
import com.optimize.elykia.reporting.application.PilotageInsightsService;
import com.optimize.elykia.reporting.application.YearEndClosureReadinessService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.YearMonth;

/**
 * Indicateurs transverses du module Pilotage (lecture seule) : clients 2027, packs tontine, personnel, paie
 * et synthèse de préparation à la clôture d'exercice annuel (Lot 6.3).
 * Les données de paie exigent les permissions paie (confidentialité) ; tout est cloisonné par agence.
 */
@RestController
@RequestMapping("/api/v1/pilotage/insights")
@RequiredArgsConstructor
public class PilotageInsightsController {

    private static final String PILOTAGE =
            "hasAnyAuthority('ROLE_ADMIN','ROLE_ROOT','ROLE_GESTIONNAIRE','ROLE_RECOVERY_MANAGER','ROLE_REPORT')";
    private static final String PAYROLL =
            "hasAnyAuthority('ROLE_PAYROLL_AUDIT','ROLE_PAYROLL_PREPARE','ROLE_PAYROLL_VALIDATE','ROLE_ADMIN','ROLE_ROOT')";
    private static final java.util.Set<String> PAYROLL_AUTHORITIES = java.util.Set.of(
            "ROLE_PAYROLL_AUDIT", "ROLE_PAYROLL_PREPARE", "ROLE_PAYROLL_VALIDATE", "ROLE_ADMIN", "ROLE_ROOT");
    private static final String STAFF =
            "hasAnyAuthority('ROLE_STAFF_VIEW','ROLE_STAFF_MANAGE','ROLE_PAYROLL_AUDIT','ROLE_ADMIN','ROLE_ROOT')";

    private final PilotageInsightsService insightsService;
    private final PayrollReportingApi payrollReportingApi;
    private final YearEndClosureReadinessService yearEndClosureReadinessService;
    private final Clock clock;

    @GetMapping("/clients")
    @PreAuthorize(PILOTAGE)
    public ResponseEntity<Response> clients(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(insightsService.clientStatusInsights(agencyId)));
    }

    @GetMapping("/packs")
    @PreAuthorize(PILOTAGE)
    public ResponseEntity<Response> packs(@RequestParam(required = false) Long sessionId, Authentication auth) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                insightsService.packSummary(sessionId, canSeeFinancials(auth))));
    }

    @GetMapping("/staff/contracts")
    @PreAuthorize(STAFF)
    public ResponseEntity<Response> contractSchedule(
            @RequestParam(defaultValue = "90") int horizonDays,
            @RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                insightsService.contractSchedule(horizonDays, agencyId)));
    }

    @GetMapping("/payroll/ledger")
    @PreAuthorize(PAYROLL)
    public ResponseEntity<Response> ledger(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long agencyId) {
        String effectiveMonth = month != null ? month : YearMonth.now(clock).toString();
        return ResponseEntity.ok(ResponseUtil.successResponse(payrollReportingApi.ledger(effectiveMonth, agencyId)));
    }

    @GetMapping("/payroll/outstanding")
    @PreAuthorize(PAYROLL)
    public ResponseEntity<Response> outstanding(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(payrollReportingApi.outstanding(agencyId)));
    }

    @GetMapping("/year-end-readiness")
    @PreAuthorize("hasAuthority('ROLE_FINANCE_VIEW') or " + PAYROLL)
    public ResponseEntity<Response> yearEndReadiness(@RequestParam(required = false) Long agencyId,
                                                     Authentication authentication) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                yearEndClosureReadinessService.snapshot(agencyId, canSeePayroll(authentication))));
    }

    private static boolean canSeePayroll(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> PAYROLL_AUTHORITIES.contains(a.getAuthority()));
    }

    private static boolean canSeeFinancials(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        return auth.getAuthorities().stream().anyMatch(a -> {
            String role = a.getAuthority();
            return "ROLE_TONTINE_PACK_MANAGE".equals(role) || "ROLE_ADMIN".equals(role);
        });
    }
}
