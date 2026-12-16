package com.optimize.elykia.bi.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.bi.application.BiAgentProfitabilityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/bi/agents")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "API BI - Rentabilité des agents")
public class BiAgentProfitabilityController {

    /** Données de rémunération : réservées aux profils paie (confidentialité). */
    private static final String PAYROLL =
            "hasAnyAuthority('ROLE_PAYROLL_AUDIT','ROLE_PAYROLL_PREPARE','ROLE_PAYROLL_VALIDATE','ROLE_ADMIN','ROLE_ROOT')";

    private final BiAgentProfitabilityService profitabilityService;
    private final Clock clock;

    @GetMapping("/profitability")
    @PreAuthorize(PAYROLL)
    @Operation(summary = "Rentabilité et classement des agents (marge générée vs coût variable de rémunération)")
    public ResponseEntity<Response> profitability(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long agencyId) {
        LocalDate today = LocalDate.now(clock);
        LocalDate from = startDate != null ? startDate : today.withDayOfMonth(1);
        LocalDate to = endDate != null ? endDate : today;
        return ResponseEntity.ok(ResponseUtil.successResponse(profitabilityService.ranking(from, to, agencyId)));
    }
}
