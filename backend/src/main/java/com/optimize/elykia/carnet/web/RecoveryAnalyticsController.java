package com.optimize.elykia.carnet.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.carnet.application.RecoveryAnalyticsService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/recovery/analytics")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Analytique Recouvrement")
@CrossOrigin
public class RecoveryAnalyticsController {

    private static final String ACCESS = "hasAnyRole('RECOVERY_MANAGER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT','REPORT')";

    private final RecoveryAnalyticsService analyticsService;

    @GetMapping("/aging")
    @PreAuthorize(ACCESS)
    public ResponseEntity<Response> aging(
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(required = false) String locality) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                analyticsService.getAgingSummary(commercialUsername, locality)));
    }

    @GetMapping("/pre-delinquency")
    @PreAuthorize(ACCESS)
    public ResponseEntity<Response> preDelinquency(
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(defaultValue = "10") int horizonDays,
            @RequestParam(defaultValue = "70") double maxPaidRatioPercent) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                analyticsService.getPreDelinquency(commercialUsername, horizonDays, maxPaidRatioPercent)));
    }

    @GetMapping("/risk-matrix")
    @PreAuthorize(ACCESS)
    public ResponseEntity<Response> riskMatrix() {
        return ResponseEntity.ok(ResponseUtil.successResponse(analyticsService.getRiskMatrix()));
    }

    @GetMapping("/tours/history")
    @PreAuthorize(ACCESS)
    public ResponseEntity<Response> tourHistory(
            @RequestParam(required = false) String recoveryManagerUsername,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                analyticsService.getTourHistory(recoveryManagerUsername, startDate, endDate, pageable)));
    }
}
