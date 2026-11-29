package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.application.StockDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Tableau de bord du stock (maquette 01), côté magasin. */
@RestController
@RequestMapping("/api/v2/stock")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Stock v2 : tableau de bord")
@CrossOrigin
public class StockDashboardController {

    private final StockDashboardService service;

    @GetMapping("/dashboard")
    @PreAuthorize(StockModuleDashboardController.MODULE_ACCESS)
    @Operation(summary = "Points d'attention, répartition du stock, flux sur 6 mois et comparaison des agences (TODAY, WEEK, MONTH, YEAR)")
    public ResponseEntity<Response> dashboard(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false, defaultValue = "MONTH") String period) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.dashboard(agencyId, period)));
    }
}
